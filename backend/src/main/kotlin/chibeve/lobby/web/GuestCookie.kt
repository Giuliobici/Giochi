package chibeve.lobby.web

import io.ktor.http.Cookie
import io.ktor.server.application.ApplicationCall

/**
 * A guest's identity in one lobby: a cookie of their own per lobby code
 * (`__Host-chibeve-guest-<code>`), HttpOnly, a week long. Only its hash is
 * stored. The unsuffixed name is read too: guests of the first versions got it.
 */
internal object GuestCookie {
    private const val PREFIX = "__Host-chibeve-guest"

    fun read(
        call: ApplicationCall,
        code: String,
    ): String = (call.request.cookies["$PREFIX-$code"] ?: call.request.cookies[PREFIX]).orEmpty()

    fun give(
        call: ApplicationCall,
        code: String,
        token: String,
    ) {
        call.response.cookies.append(
            Cookie("$PREFIX-$code", token, path = "/", httpOnly = true, secure = true, maxAge = 604800, extensions = mapOf("SameSite" to "Lax")),
        )
    }
}
