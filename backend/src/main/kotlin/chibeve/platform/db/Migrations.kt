package chibeve.platform.db

import chibeve.platform.logging.Log
import java.io.File
import java.sql.Connection

/**
 * The migration runner: every db/migrations/NNN_*.sql not yet recorded in
 * `schema_migrations` (keyed by FILE NAME), in filename order, one
 * transaction per file — if file 5 of 6 fails, 1 to 4 stay applied. An
 * advisory lock around the whole run, so two instances booting together never
 * apply a file twice.
 *
 * Until 0.27 the schema was Flyway's (`flyway_schema_history`, files named
 * V<n>__*.sql). A database Flyway migrated is adopted on the first start:
 * every version Flyway recorded as successful is recorded here under the file
 * with the same number, and only what is left is applied. The files' content
 * did not change in the move, so the schema is the same one.
 */
object Migrations {
    private const val LOCK_KEY = 7_311_042L

    fun run(
        database: Database,
        dir: File,
    ): Int {
        val files =
            dir.listFiles { f -> f.name.endsWith(".sql") }?.sortedBy { it.name }
                ?: throw IllegalStateException("migrations directory not found: ${dir.absolutePath}")

        return database.dataSource.connection.use { connection ->
            connection.run("select pg_advisory_lock($LOCK_KEY)")
            try {
                applyPending(connection, files)
            } finally {
                connection.run("select pg_advisory_unlock($LOCK_KEY)")
            }
        }
    }

    private fun applyPending(
        connection: Connection,
        files: List<File>,
    ): Int {
        connection.run(
            """
            create table if not exists schema_migrations (
              version text primary key,
              applied_at timestamptz not null default now()
            )
            """.trimIndent(),
        )
        var applied = connection.all("select version from schema_migrations") { it.getString(1) }.toSet()
        if (applied.isEmpty()) applied = adoptFlyway(connection, files)

        val pending = files.filter { it.name !in applied }
        if (pending.isEmpty()) {
            Log.info("db.migrate-done", mapOf("applied" to 0, "total" to files.size))
            return 0
        }
        Log.info("db.migrate-start", mapOf("pending" to pending.size, "total" to files.size))
        connection.autoCommit = false
        try {
            pending.forEach { applyOne(connection, it) }
        } finally {
            connection.autoCommit = true
        }
        Log.info("db.migrate-done", mapOf("applied" to pending.size, "total" to files.size))
        return pending.size
    }

    private fun adoptFlyway(
        connection: Connection,
        files: List<File>,
    ): Set<String> {
        val flyway = connection.one("select to_regclass('flyway_schema_history') is not null") { it.getBoolean(1) } == true
        if (!flyway) return emptySet()
        val versions =
            connection
                .all("select version from flyway_schema_history where success and version is not null") { it.getString(1) }
                .mapNotNull { it.toIntOrNull() }
                .toSet()
        val adopted = files.filter { it.name.substringBefore('_').toIntOrNull() in versions }.map { it.name }
        for (name in adopted) connection.execute("insert into schema_migrations (version) values (?)", name)
        Log.info("db.migrate-adopted", mapOf("from" to "flyway_schema_history", "files" to adopted.size))
        return adopted.toSet()
    }

    private fun applyOne(
        connection: Connection,
        file: File,
    ) {
        try {
            connection.run(file.readText())
            connection.execute("insert into schema_migrations (version) values (?)", file.name)
            connection.commit()
            Log.info("db.migrate-applied", mapOf("file" to file.name))
        } catch (err: Exception) {
            connection.rollback()
            Log.exception("db.migrate-error", err, mapOf("file" to file.name))
            throw err
        }
    }

    private fun Connection.run(sql: String) {
        createStatement().use { it.execute(sql) }
    }
}
