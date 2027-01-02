package chibeve.identity.web.guard

import chibeve.identity.infrastructure.IdentityModule
import chibeve.identity.web.SessionCookie
import io.ktor.http.HttpMethod
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.uri
import io.ktor.server.response.respondRedirect
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.net.URLEncoder

/**
 * The guard for a PAGE, run before static serving — after it, the file would
 * already have gone out. Whoever may not see it is sent to the login form,
 * and back where they were going afterwards. Returns whether the call was
 * answered here.
 */
internal suspend fun ApplicationCall.guardPage(
    identity: IdentityModule,
    workers: CoroutineDispatcher,
): Boolean {
    if (request.httpMethod != HttpMethod.Get && request.httpMethod != HttpMethod.Head) return false
    val permission = PagePermissions.TABLE[request.path()] ?: return false
    val raw = SessionCookie.read(this)
    if (withContext(workers) { identity.checkPermission.execute(raw, permission) }) return false
    val next = URLEncoder.encode(request.uri, Charsets.UTF_8).replace("+", "%20")
    respondRedirect("/login.html?next=$next")
    return true
}
