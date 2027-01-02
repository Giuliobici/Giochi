package it.chibeve.persistence

import java.sql.Connection
import java.sql.ResultSet
import javax.sql.DataSource

internal fun <T> DataSource.transaction(block: Connection.() -> T): T =
    connection.use { conn ->
        conn.autoCommit = false
        try {
            val value = conn.block()
            conn.commit()
            value
        } catch (error: Exception) {
            conn.rollback()
            throw error
        }
    }

internal fun Connection.execute(
    sql: String,
    vararg args: Any?,
): Int =
    prepareStatement(sql).use { stmt ->
        args.forEachIndexed { index, arg -> stmt.setObject(index + 1, arg) }
        stmt.executeUpdate()
    }

internal fun <T> Connection.one(
    sql: String,
    vararg args: Any?,
    read: (ResultSet) -> T,
): T? =
    prepareStatement(sql).use { stmt ->
        args.forEachIndexed { index, arg -> stmt.setObject(index + 1, arg) }
        stmt.executeQuery().use { rows -> if (rows.next()) read(rows) else null }
    }
