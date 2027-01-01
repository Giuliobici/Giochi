package it.chibeve

import it.chibeve.auth.Auth
import it.chibeve.auth.Reply
import kotlinx.coroutines.runBlocking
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

@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class DatabaseTest {
    private fun withDatabase(block: (Config) -> Unit) {
        val port = System.getenv("TEST_PG_PORT")
        if (port == null) {
            PostgreSQLContainer("postgres:17-alpine").use { pg ->
                pg.start()
                block(Config(8080, pg.host, pg.firstMappedPort, pg.databaseName, pg.username, pg.password))
            }
        } else {
            // Local fallback for a disposable database when Docker is unavailable.
            block(Config(8080, "127.0.0.1", port.toInt(), "postgres", "demo", "test-only"))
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
}
