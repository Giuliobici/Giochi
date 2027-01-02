package it.chibeve

import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

internal class Config(
    val port: Int,
    val jdbcUrl: String,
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

            val appPort = port("PORT", 8080)
            env["DATABASE_URL"]?.takeIf { it.isNotBlank() }?.let { return fromDatabaseUrl(appPort, it) }

            val uri =
                try {
                    URI("postgresql", null, required("DB_HOST"), port("DB_PORT", 5432), "/${required("DB_NAME")}", null, null)
                } catch (_: URISyntaxException) {
                    throw IllegalArgumentException("Invalid DB_HOST or DB_NAME")
                }
            return Config(appPort, "jdbc:$uri", required("DB_USER"), required("DB_PASSWORD"))
        }

        private fun fromDatabaseUrl(
            appPort: Int,
            value: String,
        ): Config {
            fun invalid(): Nothing = throw IllegalArgumentException("Invalid DATABASE_URL")

            val uri =
                try {
                    URI(value)
                } catch (_: URISyntaxException) {
                    // URI exceptions include their input, which contains database credentials.
                    invalid()
                }
            if (uri.scheme !in setOf("postgres", "postgresql") ||
                uri.host == null ||
                uri.port != -1 && uri.port !in 1..65535 ||
                uri.rawPath.isNullOrEmpty() ||
                uri.rawPath == "/" ||
                uri.rawFragment != null
            ) {
                invalid()
            }

            val credentials = uri.rawUserInfo?.split(":", limit = 2) ?: invalid()
            if (credentials.size != 2 || credentials.any { it.isBlank() }) invalid()

            // URLDecoder treats '+' as a space in forms, but not in URI user information.
            fun decode(part: String) = URLDecoder.decode(part.replace("+", "%2B"), StandardCharsets.UTF_8)

            val user = decode(credentials[0])
            val password = decode(credentials[1])
            if (user.isBlank() || password.isBlank()) invalid()

            // Neon supplies libpq names. pgJDBC otherwise silently ignores these options.
            val seen = mutableSetOf<String>()
            val query =
                uri.rawQuery?.split("&")?.joinToString("&") { option ->
                    val key = decode(option.substringBefore("="))
                    if (key.lowercase() in setOf("user", "password")) invalid()
                    val jdbcKey =
                        when (key) {
                            "channel_binding", "channelBinding" -> "channelBinding"
                            "connect_timeout", "connectTimeout" -> "connectTimeout"
                            else -> return@joinToString option
                        }
                    if (!seen.add(jdbcKey)) invalid()
                    val setting = decode(option.substringAfter("=", ""))
                    when (jdbcKey) {
                        "channelBinding" -> if (setting !in setOf("disable", "prefer", "require")) invalid()
                        "connectTimeout" -> if ((setting.toIntOrNull() ?: invalid()) !in 0..(Int.MAX_VALUE / 1000)) invalid()
                    }
                    "$jdbcKey=$setting"
                }

            // Keep URI escaping and connection options (e.g. sslmode), but keep login credentials out of the JDBC URL.
            val address = uri.rawAuthority.substringAfterLast('@')
            val jdbcUrl = "jdbc:postgresql://$address${uri.rawPath}" + (query?.let { "?$it" } ?: "")
            return Config(appPort, jdbcUrl, user, password)
        }
    }
}

internal fun publicOrigin(env: Map<String, String> = System.getenv()): String {
    val value = requireNotNull(env["PUBLIC_ORIGIN"] ?: env["RENDER_EXTERNAL_URL"]) { "Missing PUBLIC_ORIGIN" }
    val local = Regex("""http://localhost(:[0-9]+)?""").matches(value)
    require(local || Regex("""https://[a-zA-Z0-9.-]+(:[0-9]+)?""").matches(value)) { "Invalid PUBLIC_ORIGIN" }
    return value
}
