package it.chibeve

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.flywaydb.core.Flyway
import org.postgresql.ds.PGSimpleDataSource
import java.sql.SQLException
import javax.sql.DataSource

internal fun postgresSource(config: Config): PGSimpleDataSource =
    PGSimpleDataSource().apply {
        // Set the TCP default first so an explicit connectTimeout in the URL wins.
        connectTimeout = 15
        setURL(config.jdbcUrl)
        user = config.user
        password = config.password
    }

internal fun openDatabase(config: Config): HikariDataSource {
    val startup =
        HikariConfig().apply {
            dataSource = postgresSource(config)
            maximumPoolSize = 5
            minimumIdle = 1
            // Hikari derives the driver's login timeout from this value at pool creation.
            connectionTimeout = 30_000
            initializationFailTimeout = 5_000
            validationTimeout = 1_000
        }
    return HikariDataSource(startup).apply {
        // Keep requests and health checks responsive when the running pool is exhausted.
        connectionTimeout = 2_000
    }
}

internal fun migrate(dataSource: DataSource) =
    Flyway
        .configure()
        .dataSource(dataSource)
        .cleanDisabled(true)
        .load()
        .migrate()

internal suspend fun databaseReady(dataSource: DataSource): Boolean =
    withContext(Dispatchers.IO) {
        try {
            dataSource.connection.use { it.isValid(1) }
        } catch (_: SQLException) {
            false
        }
    }
