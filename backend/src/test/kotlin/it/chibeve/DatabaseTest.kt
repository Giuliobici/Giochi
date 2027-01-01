package it.chibeve

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.SQLException

class DatabaseTest {
    @Test
    fun migratesAnEmptyDatabaseAndKeepsAccountsOnRestart() {
        val port = System.getenv("TEST_PG_PORT")
        if (port == null) {
            PostgreSQLContainer("postgres:17-alpine").use { pg ->
                pg.start()
                checkDatabase(Config(8080, pg.host, pg.firstMappedPort, pg.databaseName, pg.username, pg.password))
            }
        } else {
            // Local fallback for a disposable database when Docker is unavailable.
            checkDatabase(Config(8080, "127.0.0.1", port.toInt(), "postgres", "demo", "test-only"))
        }
    }

    private fun checkDatabase(config: Config) {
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
}
