package chibeve.platform.db

/**
 * Where Postgres is, resolved: what the pool dials, and what a log line may
 * say about it. Not a data class: its toString must never print the password.
 */
class DatabaseTarget(
    val jdbcUrl: String,
    val user: String,
    val password: String,
) {
    /** the JDBC URL, which never carries the credentials (see DatabaseConfig) */
    val description: String get() = jdbcUrl

    override fun toString() = "DatabaseTarget($jdbcUrl, user=$user)"
}
