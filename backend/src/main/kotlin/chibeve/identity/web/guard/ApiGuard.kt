package chibeve.identity.web.guard

import chibeve.identity.infrastructure.IdentityModule
import chibeve.identity.web.SessionCookie
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.path
import io.ktor.server.response.respondText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The guard for the API, default-deny (see ApiPermissions): it runs for every
 * /api call, including paths nobody answers. Returns whether the call was
 * refused here.
 */
internal suspend fun ApplicationCall.guardApi(
    identity: IdentityModule,
    workers: CoroutineDispatcher,
): Boolean {
    val path = request.path()
    if (!path.startsWith("/api/") || path in ApiPermissions.PUBLIC || ApiPermissions.SELF_GUARDED.any { path.startsWith(it) }) return false
    val raw = SessionCookie.read(this)
    if (withContext(workers) { identity.checkPermission.execute(raw, ApiPermissions.DEFAULT) }) return false
    respondText("""{"error":"Accedi per continuare."}""", ContentType.Application.Json, HttpStatusCode.Unauthorized)
    return true
}
