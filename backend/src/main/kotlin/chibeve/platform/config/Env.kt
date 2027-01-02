package chibeve.platform.config

/**
 * The environment, read in one place. An empty variable counts as unset: a
 * `PORT=` left behind in a dashboard must fall back to the default, not crash
 * on parsing "".
 */
object Env {
    fun get(name: String): String? = System.getenv(name)?.takeIf { it.isNotEmpty() }

    fun get(
        name: String,
        default: String,
    ): String = get(name) ?: default
}
