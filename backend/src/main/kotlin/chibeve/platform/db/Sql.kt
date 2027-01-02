// The three shapes every repository's SQL takes, on the connection of the
// unit of work it belongs to.
package chibeve.platform.db

import java.sql.Connection
import java.sql.ResultSet

fun Connection.execute(
    sql: String,
    vararg args: Any?,
): Int =
    prepareStatement(sql).use { stmt ->
        args.forEachIndexed { index, arg -> stmt.setObject(index + 1, arg) }
        stmt.executeUpdate()
    }

fun <T> Connection.one(
    sql: String,
    vararg args: Any?,
    read: (ResultSet) -> T,
): T? =
    prepareStatement(sql).use { stmt ->
        args.forEachIndexed { index, arg -> stmt.setObject(index + 1, arg) }
        stmt.executeQuery().use { rows -> if (rows.next()) read(rows) else null }
    }

fun <T> Connection.all(
    sql: String,
    vararg args: Any?,
    read: (ResultSet) -> T,
): List<T> =
    prepareStatement(sql).use { stmt ->
        args.forEachIndexed { index, arg -> stmt.setObject(index + 1, arg) }
        stmt.executeQuery().use { rows -> buildList { while (rows.next()) add(read(rows)) } }
    }
