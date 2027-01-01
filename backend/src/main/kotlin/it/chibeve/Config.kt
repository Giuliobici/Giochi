package it.chibeve

internal class Config(
    val port: Int,
    val host: String,
    val databasePort: Int,
    val database: String,
    val user: String,
    val password: String,
) {
    companion object {
        fun read(env: Map<String, String> = System.getenv()): Config {
            fun required(key: String) = requireNotNull(env[key]?.takeIf { it.isNotBlank() }) { "Missing $key" }

            fun port(
                key: String,
                default: Int,
            ): Int {
                val value = env[key] ?: return default
                return requireNotNull(value.toIntOrNull()?.takeIf { it in 1..65535 }) { "Invalid $key" }
            }

            return Config(
                port = port("PORT", 8080),
                host = required("DB_HOST"),
                databasePort = port("DB_PORT", 5432),
                database = required("DB_NAME"),
                user = required("DB_USER"),
                password = required("DB_PASSWORD"),
            )
        }
    }
}
