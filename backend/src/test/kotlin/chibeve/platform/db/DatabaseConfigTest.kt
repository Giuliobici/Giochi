package chibeve.platform.db

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.postgresql.ds.PGSimpleDataSource

class DatabaseConfigTest {
    private val env =
        mapOf(
            "DB_HOST" to "localhost",
            "DB_NAME" to "game",
            "DB_USER" to "tester",
            "DB_PASSWORD" to "test-only",
        )

    @Test
    fun requiresDatabaseCredentials() {
        val target = DatabaseConfig.target(env)
        assertEquals("jdbc:postgresql://localhost:5432/game", target.jdbcUrl)
        assertFalse(target.toString().contains(env.getValue("DB_PASSWORD")))
        assertThrows(IllegalArgumentException::class.java) { DatabaseConfig.target(env - "DB_PASSWORD") }
    }

    @Test
    fun databaseUrlTakesPrecedenceAndPreservesEscapingAndSslOptions() {
        for (scheme in listOf("postgresql", "postgres")) {
            val target =
                DatabaseConfig.target(
                    env +
                        mapOf(
                            "DB_PORT" to "invalid",
                            "DATABASE_URL" to "$scheme://test%3Auser:p%40ss%3Aword+%25@db.example.org:6543/my%20db?sslmode=require",
                        ),
                )
            assertEquals("jdbc:postgresql://db.example.org:6543/my%20db?sslmode=require", target.jdbcUrl)
            assertEquals("test:user", target.user)
            assertEquals("p@ss:word+%", target.password)
            assertFalse(target.toString().contains(target.password))
            val source = PGSimpleDataSource().apply { setURL(target.jdbcUrl) }
            assertEquals("db.example.org", source.serverNames.single())
            assertEquals(6543, source.portNumbers.single())
            assertEquals("my db", source.databaseName)
            assertEquals("require", source.sslMode)
        }
    }

    @Test
    fun appliesNeonOptionsToTheDriverWithoutChangingTheEndpoint() {
        val url = "postgresql://test:secret@db-pooler.example.org/game?sslmode=require&channel_binding=require"
        val source = Database.postgresSource(DatabaseConfig.target(mapOf("DATABASE_URL" to url)))
        assertEquals("db-pooler.example.org", source.serverNames.single())
        assertEquals(5432, source.portNumbers.single())
        assertEquals("require", source.sslMode)
        assertEquals("require", source.getProperty("channelBinding"))
        assertEquals(15, source.connectTimeout)
        for (key in listOf("connectTimeout", "connect_timeout")) {
            val custom = url.replace("channel_binding", "channelBinding") + "&$key=20&ApplicationName=Chi%20beve"
            val configured = Database.postgresSource(DatabaseConfig.target(mapOf("DATABASE_URL" to custom)))
            assertEquals(20, configured.connectTimeout)
            assertEquals("require", configured.getProperty("channelBinding"))
            assertEquals("Chi beve", configured.applicationName)
        }
    }

    @Test
    fun databaseUrlSupportsDefaultPortAndIpv6() {
        val target = DatabaseConfig.target(mapOf("DATABASE_URL" to "postgresql://user:pass@[::1]/game"))
        val source = PGSimpleDataSource().apply { setURL(target.jdbcUrl) }
        assertEquals(5432, source.portNumbers.single())
        assertEquals("game", source.databaseName)
    }

    @Test
    fun invalidDatabaseUrlFailsWithoutLeakingCredentialsOrFallingBack() {
        for (url in listOf(
            "https://user:secret@db/game",
            "postgresql://user:secret@db:65536/game",
            "postgresql://user:secret@db/",
            "postgresql://user:secret@db/game#fragment",
            "postgresql://user:secret%xy@db/game",
            "postgresql://user@db/game",
            "postgresql://db/game",
            "postgresql://user:@db/game",
            "postgresql://user:secret@db/game?password=other",
            "postgresql://user:secret@db/game?channel_binding=require&channelBinding=disable",
            "postgresql://user:secret@db/game?channel_binding=invalid",
            "postgresql://user:secret@db/game?connect_timeout=10&connectTimeout=5",
            "postgresql://user:secret@db/game?connectTimeout=-1",
            "postgresql://user:secret@db/game?connectTimeout=not-a-number",
        )) {
            val failure = assertThrows(IllegalArgumentException::class.java) { DatabaseConfig.target(env + ("DATABASE_URL" to url)) }
            assertEquals("Invalid DATABASE_URL", failure.message)
            assertEquals(null, failure.cause)
        }
        assertEquals("jdbc:postgresql://localhost:5432/game", DatabaseConfig.target(env + ("DATABASE_URL" to "")).jdbcUrl)
    }
}
