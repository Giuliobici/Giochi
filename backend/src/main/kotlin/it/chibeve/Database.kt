package it.chibeve

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.flywaydb.core.Flyway
import org.postgresql.ds.PGSimpleDataSource
import java.sql.SQLException
import javax.sql.DataSource

internal fun openDatabase(config: Config): HikariDataSource {
    val postgres =
        PGSimpleDataSource().apply {
            serverNames = arrayOf(config.host)
            portNumbers = intArrayOf(config.databasePort)
            databaseName = config.database
            user = config.user
            password = config.password
            connectTimeout = 5
        }
    return HikariDataSource(
        HikariConfig().apply {
            dataSource = postgres
            maximumPoolSize = 5
            minimumIdle = 1
            connectionTimeout = 2000
            validationTimeout = 1000
        },
    )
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
