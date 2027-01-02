@file:Suppress(
    "ktlint:standard:chain-method-continuation",
    "ktlint:standard:multiline-expression-wrapping",
    "ktlint:standard:no-blank-line-before-rbrace",
)

package it.chibeve

import it.chibeve.auth.Auth
import it.chibeve.auth.Reply
import it.chibeve.lobby.application.LobbyService
import it.chibeve.lobby.body
import it.chibeve.lobby.command
import it.chibeve.lobby.infrastructure.PostgresLobbyUnitOfWork
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestMethodOrder
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.SQLException
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class DatabaseTest {
    private fun withDatabase(block: (Config) -> Unit) {
        val port = System.getenv("TEST_PG_PORT")
        if (port == null) {
            PostgreSQLContainer("postgres:17-alpine").use { pg ->
                pg.start()
                block(
                    Config.read(
                        mapOf(
                            "DATABASE_URL" to
                                "postgresql://${pg.username}:${pg.password}@${pg.host}:${pg.firstMappedPort}/${pg.databaseName}?sslmode=disable",
                        ),
                    ),
                )
            }
        } else {
            // Local fallback for a disposable database when Docker is unavailable.
            block(Config.read(mapOf("DATABASE_URL" to "postgresql://demo:test-only@127.0.0.1:$port/postgres")))
        }
    }

    @Test
    fun concurrentLobbyJoinsNeverExceedTenPlayers() =
        withDatabase { config ->
            openDatabase(config).use { pool ->
                migrate(pool)
                val auth = Auth(pool)
                val ip = "192.0.2.45"
                val anonymous = auth.session("", ip)
                val fields = mapOf("email" to "capacity@example.invalid", "password" to "fifteen digits and more")
                val registration = auth.action(
                    "register",
                    requireNotNull(anonymous.cookie),
                    anonymous.body.getValue("csrf"),
                    ip,
                    fields,
                )
                auth.action(
                    "verify",
                    requireNotNull(anonymous.cookie),
                    anonymous.body.getValue("csrf"),
                    ip,
                    mapOf("token" to requireNotNull(registration.message).token),
                )
                val signedIn = auth.action(
                    "login",
                    requireNotNull(anonymous.cookie),
                    anonymous.body.getValue("csrf"),
                    ip,
                    fields,
                )
                val service = LobbyService(PostgresLobbyUnitOfWork(pool))
                val created = service.create(requireNotNull(signedIn.cookie), signedIn.body.getValue("csrf"))
                val code = kotlinx.serialization.json.Json.parseToJsonElement(created.body)
                    .jsonObject.getValue("lobby").jsonObject.getValue("code").jsonPrimitive.content
                val executor = Executors.newFixedThreadPool(15)
                try {
                    val results = executor.invokeAll(
                        (1..15).map { index ->
                            Callable { service.join(code, "Guest $index", false, "") }
                        },
                    ).map { it.get() }
                    assertEquals(9, results.count { it.status == 201 })
                    assertEquals(6, results.count { it.status == 409 })
                    val guest = requireNotNull(results.first { it.status == 201 }.guestToken)
                    val snapshot = service.read(code, "", guest)
                    val players = kotlinx.serialization.json.Json.parseToJsonElement(snapshot.body)
                        .jsonObject.getValue("players").jsonArray
                    assertEquals(10, players.size)
                } finally {
                    executor.shutdownNow()
                }
            }
        }

    @Test
    @Order(1)
    fun migratesAnEmptyDatabaseAndKeepsAccountsOnRestart() =
        withDatabase { config ->
            val pool = openDatabase(config)
            pool.use {
                assertTrue(migrate(pool).migrationsExecuted >= 1)
                assertTrue(runBlocking { databaseReady(pool) })
                pool.connection.use { connection ->
                    val insert = "INSERT INTO accounts (email, password_hash) VALUES ('uno@example.invalid', 'test-hash')"
                    connection.createStatement().use { statement ->
                        assertEquals(1, statement.executeUpdate(insert))
                        val error = assertThrows(SQLException::class.java) { statement.executeUpdate(insert) }
                        assertEquals("23505", error.sqlState)
                    }
                }
            }
            assertFalse(runBlocking { databaseReady(pool) })
            openDatabase(config).use { restarted ->
                assertEquals(0, migrate(restarted).migrationsExecuted)
                restarted.connection.use { connection ->
                    connection.createStatement().use { statement ->
                        statement.executeQuery("SELECT count(*) FROM accounts WHERE verified_at IS NULL").use { rows ->
                            assertTrue(rows.next())
                            assertEquals(1, rows.getInt(1))
                        }
                    }
                }
            }
        }

    private fun withAuth(block: (Auth) -> Unit) =
        withDatabase { config ->
            openDatabase(config).use {
                migrate(it)
                block(Auth(it))
            }
        }

    @Test
    fun verifiesOnceRotatesSessionsAndRevokesAccess() =
        withAuth { auth ->
            val ip = "192.0.2.1"
            val guest = auth.session("", ip)
            val fields = mapOf("email" to "Tester@example.invalid", "password" to "fifteen digits and more")

            fun act(
                session: Reply,
                action: String,
                data: Map<String, String> = fields,
            ) = auth.action(action, requireNotNull(session.cookie), session.body.getValue("csrf"), ip, data)
            val registered = act(guest, "register")
            val code = mapOf("token" to requireNotNull(registered.message).token)
            assertEquals(401, act(guest, "login").status)
            assertEquals(200, act(guest, "verify", code).status)
            assertEquals(400, act(guest, "verify", code).status)
            val duplicate = act(guest, "register")
            assertEquals(registered.status, duplicate.status)
            assertEquals(registered.body, duplicate.body)
            assertTrue(duplicate.message == null)
            val signedIn = act(guest, "login")
            assertEquals("tester@example.invalid", signedIn.body["email"])
            assertEquals(403, act(guest, "logout").status)
            assertEquals(401, act(signedIn, "delete", mapOf("password" to "wrong")).status)
            val recovery = act(signedIn, "forgot")
            val missing = act(signedIn, "forgot", mapOf("email" to "missing@example.invalid"))
            assertEquals(recovery.status, missing.status)
            assertEquals(recovery.body, missing.body)
            val next = fields + ("password" to "a different password")
            val reset = next + ("token" to requireNotNull(recovery.message).token)
            assertEquals(400, act(signedIn, "verify", reset).status)
            assertEquals(200, act(signedIn, "reset", reset).status)
            assertEquals(403, act(signedIn, "logout").status)
            val fresh = auth.session("", ip)
            assertEquals(400, act(fresh, "reset", reset).status)
            assertEquals(401, act(fresh, "login").status)
            val logged = act(fresh, "login", next)
            assertEquals(200, act(logged, "logout").status)
            assertEquals(403, act(logged, "delete", next).status)
            val finalSession = act(auth.session("", ip), "login", next)
            assertEquals(200, act(finalSession, "delete", next).status)
            assertEquals(401, act(auth.session("", ip), "login", next).status)
        }

    @Test
    fun requiresCsrfAndThrottlesUnknownAddresses() =
        withAuth { auth ->
            val ip = "192.0.2.2"
            val guest = auth.session("", ip)
            val cookie = requireNotNull(guest.cookie)
            val data = mapOf("email" to "unknown@example.invalid")
            assertEquals(403, auth.action("forgot", cookie, "wrong", ip, data).status)
            repeat(5) { attempt ->
                val response = auth.action("forgot", cookie, guest.body.getValue("csrf"), ip, data)
                assertEquals(if (attempt < 4) 202 else 429, response.status)
            }
        }

    @Test
    fun rejectsExpiredEmailTokens() =
        withDatabase { config ->
            openDatabase(config).use { pool ->
                migrate(pool)
                val auth = Auth(pool)
                val ip = "192.0.2.3"
                val guest = auth.session("", ip)
                val secret = requireNotNull(guest.cookie)
                val csrf = guest.body.getValue("csrf")
                val email = "expired@example.invalid"
                val fields = mapOf("email" to email, "password" to "pending test account")
                val mail = requireNotNull(auth.action("register", secret, csrf, ip, fields).message)
                pool.connection.use { c ->
                    c.prepareStatement("UPDATE email_tokens SET expires_at=now() - interval '1 minute' WHERE email=?").use {
                        it.setString(1, email)
                        assertEquals(1, it.executeUpdate())
                    }
                }
                assertEquals(400, auth.action("verify", secret, csrf, ip, mapOf("token" to mail.token)).status)
                auth.cleanup()
            }
        }

    @Test
    fun lobbyRequiresThreeReadyPlayersAndKeepsGuestCredentialsPrivate() =
        withDatabase { config ->
            openDatabase(config).use { pool ->
                migrate(pool)
                val auth = Auth(pool)
                val ip = "192.0.2.44"
                val anonymous = auth.session("", ip)
                val fields = mapOf("email" to "lobby@example.invalid", "password" to "fifteen digits and more")
                val registration = auth.action(
                    "register",
                    requireNotNull(anonymous.cookie),
                    anonymous.body.getValue("csrf"),
                    ip,
                    fields,
                )
                auth.action(
                    "verify",
                    requireNotNull(anonymous.cookie),
                    anonymous.body.getValue("csrf"),
                    ip,
                    mapOf("token" to requireNotNull(registration.message).token),
                )
                val signedIn = auth.action(
                    "login",
                    requireNotNull(anonymous.cookie),
                    anonymous.body.getValue("csrf"),
                    ip,
                    fields,
                )
                val accountCookie = requireNotNull(signedIn.cookie)
                val accountCsrf = signedIn.body.getValue("csrf")
                val service = LobbyService(PostgresLobbyUnitOfWork(pool))

                val created = service.create(accountCookie, accountCsrf)
                assertEquals(201, created.status)
                val lobby = kotlinx.serialization.json.Json.parseToJsonElement(created.body)
                    .jsonObject.getValue("lobby").jsonObject
                val code = lobby.getValue("code").jsonPrimitive.content

                val browserSession = auth.session("", "192.0.2.46")
                val first = service.join(code, "Guest One", false, requireNotNull(browserSession.cookie))
                val second = service.join(code, "Guest Two", true, "")
                assertEquals(201, first.status)
                assertEquals(201, second.status)
                assertTrue(first.guestToken != second.guestToken)

                fun guestCredentials(result: it.chibeve.lobby.application.LobbyResult): Pair<String, String> {
                    val json = kotlinx.serialization.json.Json.parseToJsonElement(result.body).jsonObject
                    val own = json.getValue("players").jsonArray
                        .single { it.jsonObject.getValue("self").jsonPrimitive.content == "true" }
                        .jsonObject
                    return requireNotNull(result.guestToken) to own.getValue("csrfToken").jsonPrimitive.content
                }

                val firstCredentials = guestCredentials(first)
                val secondCredentials = guestCredentials(second)
                val rejoined = service.join(code, "Guest One", false, requireNotNull(browserSession.cookie), firstCredentials.first)
                assertEquals(200, rejoined.status)
                assertEquals(
                    3,
                    kotlinx.serialization.json.Json.parseToJsonElement(rejoined.body).jsonObject.getValue("players").jsonArray.size,
                )
                assertEquals(
                    400,
                    service.command(
                        "ready",
                        code,
                        "",
                        firstCredentials.first,
                        firstCredentials.second,
                        kotlinx.serialization.json.buildJsonObject { put("ready", kotlinx.serialization.json.buildJsonObject {}) },
                    ).status,
                )
                // Expired presence transfers the host, without removing the disconnected player.
                val hostId = lobby.getValue("hostPlayerId").jsonPrimitive.content
                pool.connection.use { connection ->
                    connection.prepareStatement("UPDATE lobby_players SET last_seen_at=now()-interval '1 minute' WHERE id=?").use {
                        it.setObject(1, java.util.UUID.fromString(hostId))
                        it.executeUpdate()
                    }
                }
                val transferred = kotlinx.serialization.json.Json.parseToJsonElement(
                    service.read(code, "", firstCredentials.first).body,
                ).jsonObject
                assertTrue(
                    transferred.getValue("players").jsonArray.single {
                        it.jsonObject.getValue("self").jsonPrimitive.content == "true"
                    }.jsonObject.getValue("host").jsonPrimitive.content == "true",
                )
                service.read(code, accountCookie, "")
                assertEquals(
                    200,
                    service.command(
                        "transfer",
                        code,
                        "",
                        firstCredentials.first,
                        firstCredentials.second,
                        kotlinx.serialization.json.buildJsonObject { put("playerId", hostId) },
                    ).status,
                )
                val beforeReady = service.command(
                    "start",
                    code,
                    accountCookie,
                    "",
                    accountCsrf,
                    kotlinx.serialization.json.buildJsonObject {},
                )
                assertEquals(409, beforeReady.status)

                for ((token, csrf) in listOf(firstCredentials, secondCredentials)) {
                    val commandId = java.util.UUID.randomUUID().toString()
                    assertEquals(
                        200,
                        service.command(
                            "ready",
                            code,
                            "",
                            token,
                            csrf,
                            kotlinx.serialization.json.buildJsonObject { put("ready", true) },
                            commandId,
                        ).status,
                    )
                    // Replaying the same command must return its original result, not apply the new payload.
                    assertEquals(
                        200,
                        service.command(
                            "ready",
                            code,
                            "",
                            token,
                            csrf,
                            kotlinx.serialization.json.buildJsonObject { put("ready", false) },
                            commandId,
                        ).status,
                    )
                    val current = service.read(code, "", token)
                    val ownPlayer = kotlinx.serialization.json.Json.parseToJsonElement(current.body)
                        .jsonObject.getValue("players").jsonArray.single {
                            it.jsonObject.getValue("self").jsonPrimitive.content == "true"
                        }.jsonObject
                    assertEquals("true", ownPlayer.getValue("ready").jsonPrimitive.content)
                    assertEquals(
                        1,
                        kotlinx.serialization.json.Json.parseToJsonElement(current.body).jsonObject.getValue("players").jsonArray.count {
                            "csrfToken" in it.jsonObject
                        },
                    )
                }
                val started = service.command(
                    "start",
                    code,
                    accountCookie,
                    "",
                    accountCsrf,
                    kotlinx.serialization.json.buildJsonObject {},
                )
                assertEquals(200, started.status)
                assertEquals(
                    "playing",
                    kotlinx.serialization.json.Json.parseToJsonElement(started.body)
                        .jsonObject.getValue("lobby").jsonObject.getValue("status").jsonPrimitive.content,
                )
                assertEquals(
                    200,
                    service.command(
                        "leave",
                        code,
                        accountCookie,
                        "",
                        accountCsrf,
                        kotlinx.serialization.json.buildJsonObject {},
                    ).status,
                )
                val afterHostLeave = service.read(code, "", firstCredentials.first)
                val remainingPlayers = kotlinx.serialization.json.Json.parseToJsonElement(afterHostLeave.body)
                    .jsonObject.getValue("players").jsonArray
                assertTrue(
                    remainingPlayers.single {
                        it.jsonObject.getValue("self").jsonPrimitive.content == "true"
                    }.jsonObject.getValue("host").jsonPrimitive.content == "true",
                )
                pool.connection.use { connection ->
                    connection.prepareStatement("UPDATE lobbies SET expires_at=now()-interval '1 second' WHERE code=?").use {
                        it.setString(1, code)
                        it.executeUpdate()
                    }
                }
                service.cleanupExpired()
                assertEquals(404, service.read(code, "", firstCredentials.first).status)
            }
        }

}
