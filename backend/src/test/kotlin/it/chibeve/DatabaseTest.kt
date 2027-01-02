@file:Suppress(
    "ktlint:standard:chain-method-continuation",
    "ktlint:standard:multiline-expression-wrapping",
    "ktlint:standard:no-blank-line-before-rbrace",
)

package it.chibeve

import it.chibeve.auth.Auth
import it.chibeve.auth.Reply
import it.chibeve.lobby.application.LobbyService
import it.chibeve.lobby.application.tokenHash
import it.chibeve.lobby.body
import it.chibeve.lobby.command
import it.chibeve.lobby.infrastructure.PostgresLobbyUnitOfWork
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestMethodOrder
import org.postgresql.ds.PGSimpleDataSource
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class DatabaseTest {
    private fun withDatabase(
        authDelaySeconds: Int = 0,
        block: (Config) -> Unit,
    ) {
        val port = System.getenv("TEST_PG_PORT")
        if (port == null) {
            PostgreSQLContainer("postgres:17-alpine").use { pg ->
                if (authDelaySeconds > 0) pg.withCommand("postgres", "-c", "pre_auth_delay=$authDelaySeconds")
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
    fun coldStartAllowsSlowPostgresLoginAndKeepsShortPoolWaits() =
        withDatabase(authDelaySeconds = 3) { config ->
            openDatabase(config).use { pool ->
                assertEquals(30, pool.unwrap(PGSimpleDataSource::class.java).loginTimeout)
                assertEquals(2_000L, pool.connectionTimeout)
                assertTrue(runBlocking { databaseReady(pool) })
            }
        }

    @Test
    fun concurrentLobbyJoinsNeverExceedTenPlayers() =
        withDatabase { config ->
            openDatabase(config).use { pool ->
                migrate(pool)
                val auth = Auth(pool)
                val ip = "192.0.2.45"
                val signedIn = auth.register(ip, "capacity")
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
                    val insert = "INSERT INTO accounts (username, password_hash) VALUES ('uno', 'test-hash')"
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
                        statement.executeQuery("SELECT count(*) FROM accounts WHERE username='uno'").use { rows ->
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

    private fun Auth.register(
        ip: String,
        username: String,
        password: String = "fifteen digits and more",
    ): Reply {
        val anonymous = session("", ip)
        return action(
            "register",
            requireNotNull(anonymous.cookie),
            anonymous.body.getValue("csrf"),
            ip,
            mapOf("username" to username, "password" to password),
        ).also { assertEquals(201, it.status) }
    }

    @Test
    fun registersImmediatelyAndRotatesSessionsWithoutEmail() =
        withAuth { auth ->
            val ip = "192.0.2.1"
            val guest = auth.session("", ip)
            val fields = mapOf("username" to "Tester", "password" to "fifteen digits and more")

            fun act(
                session: Reply,
                action: String,
                data: Map<String, String> = fields,
            ) = auth.action(action, requireNotNull(session.cookie), session.body.getValue("csrf"), ip, data)

            assertEquals(401, act(guest, "login").status)
            val member = act(guest, "register")
            assertEquals(201, member.status)
            assertEquals("tester", member.body["username"])
            assertTrue(member.cookie != guest.cookie)
            assertEquals(403, act(guest, "logout", emptyMap()).status)
            assertEquals("tester", auth.session(requireNotNull(member.cookie), ip).body["username"])

            val fresh = auth.session("", ip)
            assertEquals(409, act(fresh, "register").status)
            assertEquals(400, act(fresh, "register", fields + ("username" to "tester@example.invalid")).status)
            val second = act(fresh, "login", fields + ("username" to "TESTER"))
            assertEquals(200, second.status)
            assertEquals(
                401,
                act(member, "change-password", mapOf("password" to "wrong", "newPassword" to "another strong password")).status,
            )
            val changed = act(
                member,
                "change-password",
                mapOf(
                    "password" to fields.getValue("password"),
                    "newPassword" to "another strong password",
                ),
            )
            assertEquals(200, changed.status)
            assertTrue(changed.cookie != member.cookie)
            assertEquals(403, act(member, "logout", emptyMap()).status)
            assertEquals(403, act(second, "logout", emptyMap()).status)
            val login = auth.session("", ip)
            assertEquals(401, act(login, "login").status)
            val logged = act(login, "login", fields + ("password" to "another strong password"))
            assertEquals(200, logged.status)
            assertEquals(401, act(logged, "delete", mapOf("password" to "wrong")).status)
            assertEquals(200, act(logged, "delete", mapOf("password" to "another strong password")).status)
            assertEquals(403, act(changed, "logout", emptyMap()).status)
            assertEquals(401, act(auth.session("", ip), "login", fields + ("password" to "another strong password")).status)
        }

    @Test
    fun requiresCsrfAndThrottlesUnknownUsernames() =
        withAuth { auth ->
            val ip = "192.0.2.2"
            val guest = auth.session("", ip)
            val cookie = requireNotNull(guest.cookie)
            val data = mapOf("username" to "unknown", "password" to "wrong password")
            assertEquals(403, auth.action("login", cookie, "wrong", ip, data).status)
            repeat(9) { attempt ->
                val response = auth.action("login", cookie, guest.body.getValue("csrf"), ip, data)
                assertEquals(if (attempt < 8) 401 else 429, response.status)
            }
        }

    @Test
    fun concurrentRegistrationsCreateOnlyOneAccount() =
        withDatabase { config ->
            openDatabase(config).use { pool ->
                migrate(pool)
                val auth = Auth(pool)
                val sessions = (1..4).map { auth.session("", "192.0.2.$it") }
                val executor = Executors.newFixedThreadPool(4)
                try {
                    val results = executor.invokeAll(
                        sessions.mapIndexed { index, session ->
                            Callable {
                                auth.action(
                                    "register",
                                    requireNotNull(session.cookie),
                                    session.body.getValue("csrf"),
                                    "192.0.2.${index + 1}",
                                    mapOf("username" to "same-user", "password" to "a very long password"),
                                ).status
                            }
                        },
                    ).map { it.get() }
                    assertEquals(1, results.count { it == 201 })
                    assertEquals(3, results.count { it == 409 })
                    pool.connection.use { connection ->
                        connection.createStatement().use { statement ->
                            statement.executeQuery("SELECT count(*) FROM accounts WHERE username='same-user'").use { rows ->
                                assertTrue(rows.next())
                                assertEquals(1, rows.getInt(1))
                            }
                        }
                    }
                } finally {
                    executor.shutdownNow()
                }
            }
        }

    @Test
    fun migratesLegacyAccountsAndRetainsIdentity() =
        withDatabase { config ->
            openDatabase(config).use { pool ->
                Flyway.configure().dataSource(pool).target("5").cleanDisabled(true).load().migrate()
                val originalId = UUID.randomUUID()
                val lobbyId = UUID.randomUUID()
                val hostId = UUID.randomUUID()
                val originalSession = "test-legacy-session"
                val password = "legacy password unchanged"
                val hash = Argon2PasswordEncoder(16, 32, 1, 19456, 2).encode(password)
                pool.connection.use { connection ->
                    connection.prepareStatement("INSERT INTO accounts(id, email, password_hash, verified_at) VALUES (?, ?, ?, now())").use {
                        it.setObject(1, originalId)
                        it.setString(2, "legacy@example.invalid")
                        it.setString(3, hash)
                        assertEquals(1, it.executeUpdate())
                    }
                    connection.prepareStatement("INSERT INTO sessions VALUES (?, ?, ?, now()+interval '7 days')").use {
                        it.setString(1, tokenHash(originalSession))
                        it.setString(2, "legacy-csrf")
                        it.setObject(3, originalId)
                        assertEquals(1, it.executeUpdate())
                    }
                    connection.prepareStatement("INSERT INTO lobbies(id, code) VALUES (?, 'ABC234')").use {
                        it.setObject(1, lobbyId)
                        assertEquals(1, it.executeUpdate())
                    }
                    connection.prepareStatement(
                        "INSERT INTO lobby_players(id, lobby_id, account_id, display_name) VALUES (?, ?, ?, 'legacy')",
                    ).use {
                        it.setObject(1, hostId)
                        it.setObject(2, lobbyId)
                        it.setObject(3, originalId)
                        assertEquals(1, it.executeUpdate())
                    }
                    connection.prepareStatement("UPDATE lobbies SET host_player_id=? WHERE id=?").use {
                        it.setObject(1, hostId)
                        it.setObject(2, lobbyId)
                        assertEquals(1, it.executeUpdate())
                    }
                }
                assertTrue(migrate(pool).migrationsExecuted >= 2)
                val auth = Auth(pool)
                val restored = auth.session(originalSession, "192.0.2.3")
                assertEquals("legacy@example.invalid", restored.body["username"])
                assertEquals("legacy-csrf", restored.body["csrf"])
                val existingLobby = LobbyService(PostgresLobbyUnitOfWork(pool)).read("ABC234", originalSession, "")
                assertEquals(200, existingLobby.status)
                assertEquals(hostId, existingLobby.view?.actor?.playerId)
                val anon = auth.session("", "192.0.2.3")
                val result = auth.action(
                    "login",
                    requireNotNull(anon.cookie),
                    anon.body.getValue("csrf"),
                    "192.0.2.3",
                    mapOf("username" to "legacy@example.invalid", "password" to password),
                )
                assertEquals(200, result.status)
                assertEquals("legacy@example.invalid", result.body["username"])
                pool.connection.use { connection ->
                    connection.createStatement().use { statement ->
                        statement.executeQuery("SELECT id FROM accounts WHERE username='legacy@example.invalid'").use { row ->
                            assertTrue(row.next())
                            assertEquals(originalId, row.getObject(1, UUID::class.java))
                        }
                        statement.executeQuery("SELECT to_regclass('public.email_tokens') IS NULL").use { row ->
                            assertTrue(row.next())
                            assertTrue(row.getBoolean(1))
                        }
                    }
                }
            }
        }

    @Test
    fun lobbyRequiresThreeReadyPlayersAndKeepsGuestCredentialsPrivate() =
        withDatabase { config ->
            openDatabase(config).use { pool ->
                migrate(pool)
                val auth = Auth(pool)
                val ip = "192.0.2.44"
                val signedIn = auth.register(ip, "lobby")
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
