package chibeve.identity.web

import io.ktor.http.Cookie
import io.ktor.server.application.ApplicationCall

/**
 * The session cookie, `__Host-chibeve`: Secure, HttpOnly, SameSite=Lax, a
 * week long, path "/". The browser never keeps a token anywhere a script can
 * read it. Changing its name signs everybody out.
 */
internal object SessionCookie {
    const val NAME = "__Host-chibeve"

    fun read(call: ApplicationCall): String = call.request.cookies[NAME].orEmpty()

    /** a new secret, or "" to clear the cookie */
    fun set(
        call: ApplicationCall,
        secret: String,
    ) {
        call.response.cookies.append(
            Cookie(
                name = NAME,
                value = secret,
                path = "/",
                httpOnly = true,
                secure = true,
                maxAge = if (secret.isEmpty()) 0 else 604800,
                extensions = mapOf("SameSite" to "Lax"),
            ),
        )
    }
}
