package chibeve.api.support

import chibeve.platform.db.DatabaseTarget
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.DriverManager

/**
 * One Postgres for the whole run, in a container that goes away with it, and a
 * fresh database inside it for every test — so one test's accounts are never
 * another's. Same major as compose.yaml's db.
 */
object ThrowawayPostgres {
    private val container: PostgreSQLContainer by lazy {
        PostgreSQLContainer("postgres:17-alpine")
            .withUsername("chibeve")
            .withPassword("chibeve")
            .withDatabaseName("chibeve_test")
            .also { it.start() }
    }

    /** a brand-new empty database; the server migrates it itself, as production does */
    fun freshDatabase(label: String): DatabaseTarget {
        val name = "t_${label.lowercase().replace(Regex("[^a-z0-9]+"), "_")}_${System.nanoTime() % 1_000_000}"
        DriverManager.getConnection(container.jdbcUrl, container.username, container.password).use { admin ->
            admin.createStatement().use { it.execute("create database \"$name\"") }
        }
        val url = container.jdbcUrl.replace(Regex("/chibeve_test(\\?|$)"), "/$name$1")
        return DatabaseTarget(url, container.username, container.password)
    }
}
