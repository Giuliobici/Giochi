package chibeve.platform.config

/**
 * The exact origin the pages are served from, without a trailing slash. Every
 * state-changing request must carry it in `Origin`: the cookies are SameSite=Lax,
 * and this is the other half of what keeps another site from acting for a player.
 */
object PublicOrigin {
    private val local = Regex("""http://localhost(:[0-9]+)?""")
    private val public = Regex("""https://[a-zA-Z0-9.-]+(:[0-9]+)?""")

    fun read(env: Map<String, String> = System.getenv()): String {
        val value = requireNotNull(env["PUBLIC_ORIGIN"] ?: env["RENDER_EXTERNAL_URL"]) { "Missing PUBLIC_ORIGIN" }
        require(local.matches(value) || public.matches(value)) { "Invalid PUBLIC_ORIGIN" }
        return value
    }
}
