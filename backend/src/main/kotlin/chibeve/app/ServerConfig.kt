package chibeve.app

import chibeve.platform.config.PublicOrigin
import chibeve.platform.db.DatabaseConfig
import chibeve.platform.db.DatabaseTarget
import java.io.File

/**
 * Everything the server needs to start, decided before it starts. Production
 * reads it from the environment (fromEnvironment); the API tests build one
 * pointing at a throwaway Postgres and a free port — the same startup code
 * runs in both, which is the point.
 */
data class ServerConfig(
    /** 0 asks for any free port: ChibeveServer.port says which one it got */
    val port: Int,
    val database: DatabaseTarget,
    /** the exact origin every state-changing request must come from */
    val origin: String,
    val staticDir: File,
    val migrationsDir: File,
) {
    companion object {
        fun fromEnvironment(env: Map<String, String> = System.getenv()) =
            ServerConfig(
                port = port(env),
                database = DatabaseConfig.target(env),
                origin = PublicOrigin.read(env),
                staticDir = File(env["STATIC_DIR"]?.takeIf { it.isNotBlank() } ?: "frontend/dist"),
                migrationsDir = File(env["MIGRATIONS_DIR"]?.takeIf { it.isNotBlank() } ?: "db/migrations"),
            )

        /** PORT, as Render sets it; 8080 when it is not set */
        fun port(env: Map<String, String>): Int {
            val value = env["PORT"]?.takeIf { it.isNotEmpty() } ?: return 8080
            return requireNotNull(value.toIntOrNull()?.takeIf { it in 1..65535 }) { "Invalid PORT" }
        }
    }
}
