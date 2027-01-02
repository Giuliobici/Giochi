package chibeve.lobby.infrastructure.persistence

import chibeve.game.domain.model.Intensity
import chibeve.game.domain.model.Mode
import chibeve.lobby.domain.model.Lobby
import chibeve.lobby.domain.model.LobbyChange
import chibeve.lobby.domain.model.LobbySettings
import chibeve.lobby.domain.model.LobbyStatus
import chibeve.lobby.domain.model.NewMember
import chibeve.lobby.domain.model.Player
import chibeve.lobby.domain.port.LobbyRepository
import chibeve.platform.db.execute
import chibeve.platform.db.one
import java.sql.Connection
import java.util.UUID

internal class PostgresLobbyRepository(
    private val c: Connection,
) : LobbyRepository {
    override fun lock(code: String): UUID? =
        c.one("SELECT id FROM lobbies WHERE code=? AND expires_at>now() FOR UPDATE", code.uppercase()) { it.getObject(1, UUID::class.java) }

    override fun load(id: UUID): Lobby {
        val members =
            c
                .prepareStatement(
                    """SELECT id, display_name, is_ready OR local_seat, alcohol_enabled, local_seat OR last_seen_at>now()-interval '45 seconds', points,
                (SELECT p.id FROM player_photos p WHERE p.player_id=lobby_players.id) AS photo
                FROM lobby_players WHERE lobby_id=? ORDER BY seat NULLS LAST, joined_at, id""",
                ).use {
                    it.setObject(1, id)
                    it.executeQuery().use { rows ->
                        buildList {
                            while (rows.next()) {
                                add(
                                    Player(
                                        rows.getObject(1, UUID::class.java),
                                        rows.getString(2),
                                        rows.getBoolean(3),
                                        rows.getBoolean(4),
                                        rows.getBoolean(5),
                                        rows.getInt(6),
                                        rows.getObject(7, UUID::class.java),
                                    ),
                                )
                            }
                        }
                    }
                }
        return requireNotNull(
            c.one(
                """SELECT code, host_player_id, status, mode, intensity, version, round_number, rotation,custom_cards,
 (SELECT string_agg(instruction || ' · ' || (ends-round_number+1),chr(10) ORDER BY started)
 FROM lobby_rules WHERE lobby_id=lobbies.id AND round_number BETWEEN started+1 AND ends),shared_phone, revealed_version=version, skip_votes, random_order
 FROM lobbies WHERE id=?""",
                id,
            ) {
                Lobby(
                    id,
                    it.getString(1),
                    it.getObject(2, UUID::class.java),
                    LobbyStatus.valueOf(it.getString(3).uppercase()),
                    LobbySettings(
                        Mode.valueOf(it.getString(4).uppercase()),
                        Intensity.valueOf(it.getString(5).uppercase()),
                        (
                            it.getString(8)
                                ?: it.getString(4)
                        ).split(",").map { name -> Mode.valueOf(name.uppercase()) },
                        it.getBoolean(14),
                    ),
                    it.getLong(6),
                    it.getInt(7),
                    members,
                    it.getString(9).lines().filter(String::isNotBlank),
                    it.getString(10)?.lines().orEmpty(),
                    it.getBoolean(11),
                    it.getBoolean(12),
                    it.getString(13).split(",").filter(String::isNotEmpty).map(UUID::fromString).toSet(),
                )
            },
        )
    }

    override fun create(
        id: UUID,
        code: String,
        host: UUID,
        accountId: UUID,
    ): Boolean {
        if (c.execute("INSERT INTO lobbies(id, code, host_player_id) VALUES (?, ?, ?) ON CONFLICT(code) DO NOTHING", id, code, host) ==
            0
        ) {
            return false
        }
        check(
            c.execute(
                """INSERT INTO lobby_players(id, lobby_id, account_id, display_name, is_ready)
                SELECT ?, ?, id, COALESCE(left(split_part(username, '@', 1), 20), 'Host'), true FROM accounts WHERE id=?""",
                host,
                id,
                accountId,
            ) == 1,
        )
        return true
    }

    override fun join(
        id: UUID,
        player: NewMember,
    ) {
        c.execute(
            """INSERT INTO lobby_players(id, lobby_id, account_id, guest_token_hash, csrf_token, display_name, alcohol_enabled, local_seat)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
            player.id,
            id,
            player.accountId,
            player.guestHash,
            player.guestCsrf,
            player.name,
            player.alcohol,
            player.local,
        )
        if (player.local)c.execute("UPDATE lobbies SET shared_phone=true WHERE id=?", id)
    }

    override fun touch(playerId: UUID) {
        c.execute("UPDATE lobby_players SET last_seen_at=now() WHERE id=? AND last_seen_at<now()-interval '5 seconds'", playerId)
    }

    override fun renew(id: UUID) {
        c.execute(
            "UPDATE lobbies SET expires_at=now()+interval '12 hours' WHERE id=? AND expires_at<now()+interval '11 hours 55 minutes'",
            id,
        )
    }

    override fun replaceHost(
        id: UUID,
        host: UUID,
    ) {
        c.execute("UPDATE lobbies SET host_player_id=?, version=version+1 WHERE id=? AND host_player_id IS DISTINCT FROM ?", host, id, host)
    }

    override fun apply(
        id: UUID,
        change: LobbyChange,
    ) {
        when (change) {
            LobbyChange.Reveal -> c.execute("UPDATE lobbies SET revealed_version=version+1 WHERE id=?", id)
            is LobbyChange.Card -> c.execute("UPDATE lobbies SET custom_cards=custom_cards||chr(10)||? WHERE id=?", change.text, id)
            is LobbyChange.Ready ->
                c.execute(
                    "UPDATE lobby_players SET is_ready=?, last_seen_at=now() WHERE id=?",
                    change.value,
                    change.playerId,
                )
            is LobbyChange.Alcohol ->
                c.execute(
                    "UPDATE lobby_players SET alcohol_enabled=?, last_seen_at=now() WHERE id=?",
                    change.enabled,
                    change.playerId,
                )
            is LobbyChange.Configure -> configure(id, change.settings)
            is LobbyChange.Transfer -> c.execute("UPDATE lobbies SET host_player_id=? WHERE id=?", change.target, id)
            is LobbyChange.Remove -> {
                c.execute("UPDATE lobbies SET host_player_id=? WHERE id=?", change.nextHost, id)
                c.execute("DELETE FROM lobby_players WHERE id=? AND lobby_id=?", change.playerId, id)
            }
            is LobbyChange.Seats ->
                change.order.forEachIndexed { seat, player ->
                    c.execute("UPDATE lobby_players SET seat=? WHERE id=? AND lobby_id=?", seat, player, id)
                }
            is LobbyChange.Skip -> c.execute("UPDATE lobbies SET skip_votes=? WHERE id=?", change.votes.joinToString(","), id)
            LobbyChange.Close -> c.execute("DELETE FROM lobbies WHERE id=?", id)
            LobbyChange.Start -> c.execute("UPDATE lobbies SET status='playing', skip_votes='', round_number=round_number+1 WHERE id=?", id)
            is LobbyChange.Again -> {
                configure(id, change.settings)
                c.execute("UPDATE lobbies SET status='waiting' WHERE id=?", id)
                c.execute("UPDATE lobby_players SET is_ready=false WHERE lobby_id=?", id)
            }
            is LobbyChange.Rename -> c.execute("UPDATE lobby_players SET display_name=? WHERE id=? AND lobby_id=?", change.name, change.playerId, id)
            is LobbyChange.Photo -> {
                c.execute("DELETE FROM player_photos WHERE player_id=?", change.playerId)
                if (change.image != null) {
                    c.execute("INSERT INTO player_photos(player_id, id, image) VALUES (?, ?, ?)", change.playerId, UUID.randomUUID(), change.image)
                }
            }
            is LobbyChange.TakeOver -> {
                c.execute(
                    """UPDATE lobby_players h SET display_name=s.display_name, points=s.points, seat=s.seat, alcohol_enabled=s.alcohol_enabled
                    FROM lobby_players s WHERE h.id=? AND s.id=? AND h.lobby_id=? AND s.lobby_id=?""",
                    change.host,
                    change.seat,
                    id,
                    id,
                )
                c.execute("DELETE FROM lobby_players WHERE id=? AND lobby_id=?", change.seat, id)
            }
        }
    }

    private fun configure(
        id: UUID,
        settings: LobbySettings,
    ) {
        c.execute(
            "UPDATE lobbies SET mode=?, intensity=?, rotation=?, random_order=? WHERE id=?",
            settings.mode.name.lowercase(),
            settings.intensity.name.lowercase(),
            settings.rotation.joinToString(",") { it.name.lowercase() },
            settings.random,
            id,
        )
    }

    override fun photo(
        id: UUID,
        photo: UUID,
    ): ByteArray? =
        c.one(
            "SELECT p.image FROM player_photos p JOIN lobby_players l ON l.id=p.player_id WHERE p.id=? AND l.lobby_id=?",
            photo,
            id,
        ) { it.getBytes(1) }

    override fun completeRound(
        id: UUID,
        losers: List<UUID>,
    ) {
        for (player in losers) c.execute("UPDATE lobby_players SET points=points+1 WHERE id=? AND lobby_id=?", player, id)
        c.execute("UPDATE lobbies SET status='finished' WHERE id=?", id)
    }

    override fun changed(id: UUID) {
        c.execute("UPDATE lobbies SET version=version+1, updated_at=now(), expires_at=now()+interval '12 hours' WHERE id=?", id)
    }

    override fun receiptExists(
        id: UUID,
        playerId: UUID,
        commandId: UUID,
    ): Boolean =
        c.one("SELECT 1 FROM lobby_command_receipts WHERE lobby_id=? AND player_id=? AND command_id=?", id, playerId, commandId) { true } ==
            true

    override fun recordReceipt(
        id: UUID,
        playerId: UUID,
        commandId: UUID,
    ) {
        c.execute(
            "INSERT INTO lobby_command_receipts(lobby_id, player_id, command_id, response) VALUES (?, ?, ?, '{}'::jsonb)",
            id,
            playerId,
            commandId,
        )
    }

    override fun cleanup() {
        c.execute("DELETE FROM lobbies WHERE expires_at<=now()")
        c.execute("DELETE FROM lobby_command_receipts WHERE created_at<now()-interval '24 hours'")
    }
}
