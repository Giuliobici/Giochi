package chibeve.platform.db

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.postgresql.ds.PGSimpleDataSource
import java.sql.Connection
import java.sql.SQLException

/**
 * The connection pool, and the one way a unit of work gets a connection:
 * [transaction], committed as a whole or rolled back as a whole. JDBC blocks:
 * callers run it off the event loop (the routes use a bounded IO dispatcher).
 * Repositories write their SQL out in full — there is no ORM between the
 * domain and the tables.
 */
class Database(
    target: DatabaseTarget,
) {
    val dataSource: HikariDataSource =
        HikariDataSource(
            HikariConfig().apply {
                dataSource = postgresSource(target)
                maximumPoolSize = 5
                minimumIdle = 1
                // Hikari derives the driver's login timeout from this value at
                // pool creation: 30 s lets a sleeping Neon compute wake up.
                connectionTimeout = 30_000
                initializationFailTimeout = 5_000
                validationTimeout = 1_000
            },
        ).apply {
            // Keep requests and health checks responsive when the running pool is exhausted.
            connectionTimeout = 2_000
        }

    fun <T> transaction(work: (Connection) -> T): T =
        dataSource.connection.use { connection ->
            connection.autoCommit = false
            try {
                val value = work(connection)
                connection.commit()
                value
            } catch (error: Exception) {
                connection.rollback()
                throw error
            }
        }

    /** whether a connection can be had right now: what /health answers */
    suspend fun ready(): Boolean =
        withContext(Dispatchers.IO) {
            try {
                dataSource.connection.use { it.isValid(1) }
            } catch (_: SQLException) {
                false
            }
        }

    fun close() = dataSource.close()

    companion object {
        fun postgresSource(target: DatabaseTarget): PGSimpleDataSource =
            PGSimpleDataSource().apply {
                // Set the TCP default first so an explicit connectTimeout in the URL wins.
                connectTimeout = 15
                setURL(target.jdbcUrl)
                user = target.user
                password = target.password
            }
    }
}
