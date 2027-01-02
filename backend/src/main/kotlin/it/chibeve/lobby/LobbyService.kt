@file:Suppress(
    "ktlint:standard:no-wildcard-imports",
    "ktlint:standard:class-signature",
    "ktlint:standard:blank-line-before-declaration",
    "ktlint:standard:multiline-expression-wrapping",
    "ktlint:standard:function-signature",
    "ktlint:standard:argument-list-wrapping",
    "ktlint:standard:statement-wrapping",
    "ktlint:standard:chain-method-continuation",
    "ktlint:standard:wrapping",
    "ktlint:standard:max-line-length",
    "ktlint:standard:binary-expression-wrapping",
    "ktlint:standard:parameter-list-wrapping",
    "ktlint:standard:function-literal",
    "ktlint:standard:try-catch-finally-spacing",
    "ktlint:standard:if-else-wrapping",
    "ktlint:standard:multiline-if-else",
    "ktlint:standard:multiline-loop",
)

package it.chibeve.lobby

import it.chibeve.auth.execute
import it.chibeve.auth.one
import kotlinx.serialization.json.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.sql.DataSource

internal data class LobbyResult(val status: Int, val body: String, val guestToken: String? = null)

private val lobbyRandom = SecureRandom()
private val lobbyBase64 = Base64.getUrlEncoder().withoutPadding()
private val lobbyAlphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"

private fun secret() = lobbyBase64.encodeToString(ByteArray(32).also(lobbyRandom::nextBytes))
private fun hash(value: String) = lobbyBase64.encodeToString(MessageDigest.getInstance("SHA-256").digest(value.toByteArray()))
private fun jsonError(message: String) = buildJsonObject { put("error", message) }.toString()

internal class LobbyService(private val db: DataSource) {
    private data class Actor(val playerId: UUID, val lobbyId: UUID, val csrf: String)

    private fun <T> tx(block: java.sql.Connection.() -> T): T = db.connection.use { c ->
        c.autoCommit = false
        try { c.block().also { c.commit() } } catch (e: Exception) { c.rollback(); throw e }
    }

    // Acquire the room lock before reading membership, commands or the roster.
    // In particular, a command waiting behind a leave must not act as the departed player.
    private fun java.sql.Connection.lockLobby(code: String): UUID? =
        one("SELECT id FROM lobbies WHERE code=? AND expires_at>now() FOR UPDATE", code.uppercase()) {
            it.getObject(1, UUID::class.java)
        }

    private fun java.sql.Connection.actor(session: String, guest: String, lobbyId: UUID): Actor? {
        if (session.isNotBlank()) {
            val member = one(
                """SELECT p.id, s.csrf FROM lobby_players p JOIN sessions s ON s.account_id=p.account_id
                WHERE p.lobby_id=? AND s.token_hash=? AND s.expires_at>now()""",
                lobbyId, hash(session),
            ) { Actor(it.getObject(1, UUID::class.java), lobbyId, it.getString(2)) }
            if (member != null) return member
        }
        if (guest.isNotBlank()) {
            return one(
                "SELECT id, csrf_token FROM lobby_players WHERE lobby_id=? AND guest_token_hash=?",
                lobbyId, hash(guest),
            ) { Actor(it.getObject(1, UUID::class.java), lobbyId, it.getString(2)) }
        }
        return null
    }

    private fun java.sql.Connection.repairHost(lobbyId: UUID) {
        // Keep the host during a short network interruption. After the presence lease
        // expires, another online member can continue. Account deletion also clears the FK.
        val next = one(
            """SELECT p.id FROM lobby_players p JOIN lobbies l ON l.id=p.lobby_id
                WHERE l.id=? AND (l.host_player_id IS NULL OR (
                    p.last_seen_at>now()-interval '45 seconds' AND NOT EXISTS (
                        SELECT 1 FROM lobby_players h WHERE h.id=l.host_player_id AND h.last_seen_at>now()-interval '45 seconds'
                    )
                ))
                ORDER BY (p.last_seen_at>now()-interval '45 seconds') DESC, p.joined_at, p.id LIMIT 1""",
            lobbyId,
        ) { it.getObject(1, UUID::class.java) } ?: return
        execute("UPDATE lobbies SET host_player_id=?, version=version+1 WHERE id=? AND host_player_id IS DISTINCT FROM ?", next, lobbyId, next)
    }

    fun create(session: String, csrf: String): LobbyResult = tx {
        val account = prepareStatement("""SELECT account_id, csrf FROM sessions
            WHERE token_hash=? AND expires_at>now() FOR UPDATE""").use {
            it.setString(1, hash(session))
            it.executeQuery().use { rs -> if (rs.next()) rs.getObject(1, UUID::class.java)?.let { id -> id to rs.getString(2) } else null }
        } ?: return@tx LobbyResult(401, jsonError("Devi accedere per creare una lobby."))
        if (!MessageDigest.isEqual(account.second.toByteArray(), csrf.toByteArray())) return@tx LobbyResult(403, jsonError("Sessione non valida."))
        var code: String
        do {
            code = (1..6).map { lobbyAlphabet[lobbyRandom.nextInt(lobbyAlphabet.length)] }.joinToString("")
        } while (prepareStatement("SELECT 1 FROM lobbies WHERE code=?").use { it.setString(1, code); it.executeQuery().use { rs -> rs.next() } })
        val lobbyId = UUID.randomUUID()
        val playerId = UUID.randomUUID()
        prepareStatement("INSERT INTO lobbies(id, code, host_player_id) VALUES (?, ?, ?)").use {
            it.setObject(1, lobbyId); it.setString(2, code); it.setObject(3, playerId); it.executeUpdate()
        }
        prepareStatement("""INSERT INTO lobby_players(id, lobby_id, account_id, display_name, is_ready)
            SELECT ?, ?, id, COALESCE(left(split_part(email, '@', 1), 20), 'Host'), true FROM accounts WHERE id=?""").use {
            it.setObject(1, playerId); it.setObject(2, lobbyId); it.setObject(3, account.first); it.executeUpdate()
        }
        LobbyResult(201, snapshot(lobbyId, playerId, account.second))
    }

    fun join(code: String, name: String, alcohol: Boolean, session: String, guest: String = ""): LobbyResult {
        val cleanName = name.trim()
        if (cleanName.length !in 2..20 || cleanName.any { it.isISOControl() }) return LobbyResult(400, jsonError("Inserisci un nome da 2 a 20 caratteri."))
        return tx {
            val lobby = prepareStatement("SELECT id, status FROM lobbies WHERE code=? AND expires_at>now() FOR UPDATE").use {
                it.setString(1, code.uppercase())
                it.executeQuery().use { rs -> if (rs.next()) rs.getObject(1, UUID::class.java) to rs.getString(2) else null }
            } ?: return@tx LobbyResult(404, jsonError("Lobby non trovata o scaduta."))
            val member = actor(session, guest, lobby.first)
            if (member != null) {
                execute("UPDATE lobby_players SET last_seen_at=now() WHERE id=?", member.playerId)
                repairHost(lobby.first)
                return@tx LobbyResult(200, snapshot(lobby.first, member.playerId, member.csrf))
            }
            if (lobby.second != "waiting") return@tx LobbyResult(409, jsonError("La partita è già iniziata."))
            val accountSession = if (session.isNotBlank()) prepareStatement(
                "SELECT account_id, csrf FROM sessions WHERE token_hash=? AND expires_at>now()",
            ).use {
                it.setString(1, hash(session))
                it.executeQuery().use { rs ->
                    if (rs.next()) rs.getObject(1, UUID::class.java)?.let { id -> id to rs.getString(2) } else null
                }
            } else null
            val accountId = accountSession?.first
            val guestToken = if (accountId == null) secret() else null
            val guestCsrf = if (guestToken != null) secret() else null
            val count = prepareStatement("SELECT count(*) FROM lobby_players WHERE lobby_id=?").use {
                it.setObject(1, lobby.first); it.executeQuery().use { rs -> rs.next(); rs.getInt(1) }
            }
            if (count >= 10) return@tx LobbyResult(409, jsonError("La lobby è al completo."))
            val playerId = UUID.randomUUID()
            prepareStatement("""INSERT INTO lobby_players(id, lobby_id, account_id, guest_token_hash, csrf_token, display_name, alcohol_enabled)
                VALUES (?, ?, ?, ?, ?, ?, ?)""").use {
                it.setObject(1, playerId); it.setObject(2, lobby.first); it.setObject(3, accountId)
                it.setString(4, guestToken?.let(::hash)); it.setString(5, guestCsrf)
                it.setString(6, cleanName); it.setBoolean(7, alcohol); it.executeUpdate()
            }
            prepareStatement("UPDATE lobbies SET version=version+1, updated_at=now(), expires_at=now()+interval '12 hours' WHERE id=?").use {
                it.setObject(1, lobby.first); it.executeUpdate()
            }
            repairHost(lobby.first)
            LobbyResult(201, snapshot(lobby.first, playerId, guestCsrf ?: accountSession?.second), guestToken)
        }
    }

    fun read(code: String, session: String, guest: String): LobbyResult = tx {
        val lobbyId = lockLobby(code) ?: return@tx LobbyResult(404, jsonError("Lobby non trovata o scaduta."))
        val actor = actor(session, guest, lobbyId) ?: return@tx LobbyResult(403, jsonError("Non fai parte di questa lobby."))
        execute("UPDATE lobby_players SET last_seen_at=now() WHERE id=?", actor.playerId)
        execute("UPDATE lobbies SET expires_at=now()+interval '12 hours' WHERE id=? AND expires_at<now()+interval '11 hours 55 minutes'", lobbyId)
        repairHost(lobbyId)
        ImpostorGames.repairDepartures(this, lobbyId)
        LobbyResult(200, snapshot(actor.lobbyId, actor.playerId, actor.csrf))
    }

    fun command(action: String, code: String, session: String, guest: String, csrf: String, fields: JsonObject, commandId: String = UUID.randomUUID().toString()): LobbyResult = tx {
        val lobbyId = lockLobby(code) ?: return@tx LobbyResult(404, jsonError("Lobby non trovata o scaduta."))
        val actor = actor(session, guest, lobbyId) ?: return@tx LobbyResult(403, jsonError("Non fai parte di questa lobby."))
        repairHost(lobbyId)
        ImpostorGames.repairDepartures(this, lobbyId)
        if (!MessageDigest.isEqual(actor.csrf.toByteArray(), csrf.toByteArray())) return@tx LobbyResult(403, jsonError("Token di sicurezza non valido."))
        val parsedCommandId = runCatching { UUID.fromString(commandId) }.getOrNull()
            ?: return@tx LobbyResult(400, jsonError("ID comando non valido."))
        val lobby = prepareStatement("SELECT host_player_id, status FROM lobbies WHERE id=? FOR UPDATE").use {
            it.setObject(1, actor.lobbyId); it.executeQuery().use { rs -> if (rs.next()) rs.getObject(1, UUID::class.java) to rs.getString(2) else null }
        } ?: return@tx LobbyResult(404, jsonError("Lobby non trovata."))
        val previous = prepareStatement("SELECT response::text FROM lobby_command_receipts WHERE lobby_id=? AND player_id=? AND command_id=?").use {
            it.setObject(1, actor.lobbyId); it.setObject(2, actor.playerId); it.setObject(3, parsedCommandId)
            it.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }
        if (previous != null) return@tx LobbyResult(200, snapshot(actor.lobbyId, actor.playerId, actor.csrf))
        val isHost = lobby.first == actor.playerId
        when (action) {
            "ready" -> {
                if (lobby.second != "waiting") return@tx LobbyResult(409, jsonError("La partita è già iniziata."))
                val ready = (fields["ready"] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull ?: return@tx LobbyResult(400, jsonError("Stato pronto non valido."))
                prepareStatement("UPDATE lobby_players SET is_ready=?, last_seen_at=now() WHERE id=?").use { it.setBoolean(1, ready); it.setObject(2, actor.playerId); it.executeUpdate() }
            }
            "alcohol" -> {
                if (lobby.second != "waiting") return@tx LobbyResult(409, jsonError("La partita è già iniziata."))
                val enabled = (fields["enabled"] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull ?: return@tx LobbyResult(400, jsonError("Preferenza non valida."))
                prepareStatement("UPDATE lobby_players SET alcohol_enabled=?, last_seen_at=now() WHERE id=?").use { it.setBoolean(1, enabled); it.setObject(2, actor.playerId); it.executeUpdate() }
            }
            "configure" -> {
                if (!isHost || lobby.second != "waiting") return@tx LobbyResult(403, jsonError("Solo l'host può configurare la lobby."))
                val mode = (fields["mode"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return@tx LobbyResult(400, jsonError("Modalità non valida."))
                val intensity = (fields["intensity"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return@tx LobbyResult(400, jsonError("Intensità non valida."))
                if (mode !in setOf("classico", "stima", "bomba", "impostore", "bugiardo", "storia", "bluff") || intensity !in setOf("soft", "medium", "intense")) return@tx LobbyResult(400, jsonError("Configurazione non valida."))
                prepareStatement("UPDATE lobbies SET mode=?, intensity=?, updated_at=now() WHERE id=?").use { it.setString(1, mode); it.setString(2, intensity); it.setObject(3, actor.lobbyId); it.executeUpdate() }
            }
            "transfer" -> {
                if (!isHost || lobby.second != "waiting") return@tx LobbyResult(403, jsonError("Solo l'host può trasferire il ruolo."))
                val target = (fields["playerId"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.let { runCatching { UUID.fromString(it) }.getOrNull() } ?: return@tx LobbyResult(400, jsonError("Giocatore non valido."))
                val exists = prepareStatement("SELECT 1 FROM lobby_players WHERE id=? AND lobby_id=?").use { it.setObject(1, target); it.setObject(2, actor.lobbyId); it.executeQuery().use { rs -> rs.next() } }
                if (!exists) return@tx LobbyResult(404, jsonError("Giocatore non trovato."))
                prepareStatement("UPDATE lobbies SET host_player_id=?, updated_at=now() WHERE id=?").use { it.setObject(1, target); it.setObject(2, actor.lobbyId); it.executeUpdate() }
            }
            "remove" -> {
                if (!isHost || lobby.second != "waiting") return@tx LobbyResult(403, jsonError("Solo l'host può rimuovere un giocatore offline."))
                val target = (fields["playerId"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.let { runCatching { UUID.fromString(it) }.getOrNull() }
                    ?: return@tx LobbyResult(400, jsonError("Giocatore non valido."))
                val removed = execute(
                    "DELETE FROM lobby_players WHERE lobby_id=? AND id=? AND id<>? AND last_seen_at<=now()-interval '45 seconds'",
                    lobbyId, target, actor.playerId,
                )
                if (removed == 0) return@tx LobbyResult(409, jsonError("Il giocatore è online o non è più nella lobby."))
            }
            "leave" -> {
                if (isHost) {
                    val nextHost = prepareStatement(
                        "SELECT id FROM lobby_players WHERE lobby_id=? AND id<>? ORDER BY (last_seen_at > now() - interval '45 seconds') DESC, joined_at, id LIMIT 1",
                    ).use {
                        it.setObject(1, actor.lobbyId)
                        it.setObject(2, actor.playerId)
                        it.executeQuery().use { rs ->
                            if (rs.next()) rs.getObject(1, UUID::class.java) else null
                        }
                    }
                    if (nextHost == null) {
                        prepareStatement("DELETE FROM lobbies WHERE id=?").use {
                            it.setObject(1, actor.lobbyId)
                            it.executeUpdate()
                        }
                        return@tx LobbyResult(200, buildJsonObject { put("left", true) }.toString())
                    }
                    prepareStatement(
                        "UPDATE lobbies SET host_player_id=? WHERE id=?",
                    ).use {
                        it.setObject(1, nextHost)
                        it.setObject(2, actor.lobbyId)
                        it.executeUpdate()
                    }
                }
                prepareStatement("DELETE FROM lobby_players WHERE id=?").use {
                    it.setObject(1, actor.playerId)
                    it.executeUpdate()
                }
                ImpostorGames.repairDepartures(this, actor.lobbyId)
                prepareStatement(
                    "UPDATE lobbies SET version=version+1, updated_at=now() WHERE id=?",
                ).use {
                    it.setObject(1, actor.lobbyId)
                    it.executeUpdate()
                }
                return@tx LobbyResult(200, buildJsonObject { put("left", true) }.toString())
            }
            "start" -> {
                if (!isHost) return@tx LobbyResult(403, jsonError("Solo l'host può avviare la partita."))
                if (lobby.second != "waiting") return@tx LobbyResult(409, jsonError("La partita è già iniziata."))
                val ready = prepareStatement("SELECT count(*), count(*) FILTER (WHERE is_ready AND last_seen_at > now() - interval '45 seconds') FROM lobby_players WHERE lobby_id=?").use {
                    it.setObject(1, actor.lobbyId); it.executeQuery().use { rs -> rs.next(); rs.getInt(1) to rs.getInt(2) }
                }
                if (ready.first < 3 || ready.first != ready.second) return@tx LobbyResult(409, jsonError("Servono almeno tre giocatori e tutti devono essere online e pronti."))
                val mode = one("SELECT mode FROM lobbies WHERE id=?", lobbyId) { it.getString(1) }
                if (mode != "impostore") return@tx LobbyResult(409, jsonError("Questa modalità non è ancora giocabile."))
                ImpostorGames.start(this, lobbyId)
            }
            "clue", "vote", "guess", "skip" -> {
                if (lobby.second != "playing") return@tx LobbyResult(409, jsonError("Non c'è una manche in corso."))
                val round = ImpostorGames.load(this, lobbyId) ?: return@tx LobbyResult(409, jsonError("Manche non trovata."))
                val next = try {
                    round.act(actor.playerId.toString(), action, fields)
                } catch (rule: GameRule) {
                    return@tx LobbyResult(rule.status, jsonError(rule.message.orEmpty()))
                }
                ImpostorGames.save(this, lobbyId, next)
            }
            "again" -> {
                if (!isHost || lobby.second != "finished") return@tx LobbyResult(403, jsonError("Solo l'host può preparare una nuova manche."))
                ImpostorGames.reset(this, lobbyId)
            }
            else -> return@tx LobbyResult(404, jsonError("Comando non riconosciuto."))
        }
        prepareStatement("UPDATE lobbies SET version=version+1, updated_at=now(), expires_at=now()+interval '12 hours' WHERE id=?").use { it.setObject(1, actor.lobbyId); it.executeUpdate() }
        val response = snapshot(actor.lobbyId, actor.playerId, actor.csrf)
        prepareStatement("INSERT INTO lobby_command_receipts(lobby_id, player_id, command_id, response) VALUES (?, ?, ?, ?::jsonb) ON CONFLICT DO NOTHING").use {
            it.setObject(1, actor.lobbyId); it.setObject(2, actor.playerId); it.setObject(3, parsedCommandId); it.setString(4, "{}"); it.executeUpdate()
        }
        LobbyResult(200, response)
    }

    fun cleanupExpired() {
        tx {
            prepareStatement("DELETE FROM lobbies WHERE expires_at <= now()").use { it.executeUpdate() }
            prepareStatement("DELETE FROM lobby_command_receipts WHERE created_at < now() - interval '24 hours'").use { it.executeUpdate() }
        }
    }

    private fun java.sql.Connection.snapshot(lobbyId: UUID, viewerId: UUID, viewerCsrf: String?): String {
        val lobby = prepareStatement("""SELECT code, status, mode, intensity, version, host_player_id, round_number
            FROM lobbies WHERE id=?""").use {
            it.setObject(1, lobbyId); it.executeQuery().use { rs ->
                if (!rs.next()) return jsonError("Lobby non trovata.")
                buildJsonObject {
                    put("code", rs.getString(1)); put("status", rs.getString(2)); put("mode", rs.getString(3))
                    put("intensity", rs.getString(4)); put("version", rs.getLong(5))
                    put("hostPlayerId", rs.getObject(6, UUID::class.java).toString())
                    put("roundNumber", rs.getInt(7))
                }
            }
        }
        val players = buildJsonArray {
            prepareStatement("""SELECT id, display_name, is_ready, alcohol_enabled, last_seen_at > now() - interval '45 seconds', points FROM lobby_players
                WHERE lobby_id=? ORDER BY joined_at, id""").use {
                it.setObject(1, lobbyId); it.executeQuery().use { rs ->
                    while (rs.next()) add(buildJsonObject {
                        val id = rs.getObject(1, UUID::class.java)
                        put("id", id.toString()); put("name", rs.getString(2))
                        put("ready", rs.getBoolean(3)); put("alcohol", rs.getBoolean(4)); put("online", rs.getBoolean(5)); put("points", rs.getInt(6))
                        put("host", id == UUID.fromString(lobby["hostPlayerId"]!!.jsonPrimitive.content))
                        put("self", id == viewerId)
                        if (id == viewerId && viewerCsrf != null) put("csrfToken", viewerCsrf)
                    })
                }
            }
        }
        return buildJsonObject {
            put("lobby", lobby)
            put("players", players)
            ImpostorGames.load(this@snapshot, lobbyId)?.let { put("game", it.view(viewerId)) }
        }.toString()
    }
}
