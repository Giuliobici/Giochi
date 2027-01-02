package chibeve.api

import chibeve.platform.db.Database
import chibeve.platform.db.DatabaseTarget
import kotlinx.coroutines.runBlocking
import org.postgresql.ds.PGSimpleDataSource
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A sleeping database (Neon's free tier) takes seconds to let the first login in: the pool must wait for it, and only then be quick. */
class DatabasePoolApiTest {
    @Test
    fun `a slow first login is waited for, and later waits are short`() {
        PostgreSQLContainer("postgres:17-alpine").withCommand("postgres", "-c", "pre_auth_delay=3").use { pg ->
            pg.start()
            val database = Database(DatabaseTarget(pg.jdbcUrl, pg.username, pg.password))
            try {
                assertEquals(30, database.dataSource.unwrap(PGSimpleDataSource::class.java).loginTimeout)
                assertEquals(2_000L, database.dataSource.connectionTimeout)
                assertTrue(runBlocking { database.ready() })
            } finally {
                database.close()
            }
        }
    }
}
