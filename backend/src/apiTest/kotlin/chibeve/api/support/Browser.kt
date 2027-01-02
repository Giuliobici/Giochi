package chibeve.api.support

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID

/**
 * A browser, as far as the API can tell: it keeps the cookies it is given
 * (Secure ones too: this is http://127.0.0.1), sends the Origin of the pages,
 * and never follows a redirect — a guard's redirect is what is asserted.
 */
class Browser(
    private val baseUrl: String,
    private val origin: String,
) {
    private val http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build()
    val cookies = linkedMapOf<String, String>()

    /** the CSRF token of the current session, once `session()` has been asked */
    var csrf: String = ""

    class Reply(
        val status: Int,
        val text: String,
        val headers: Map<String, List<String>>,
    ) {
        val json: JsonObject get() = Json.parseToJsonElement(text).jsonObject

        fun header(name: String) = headers.entries.firstOrNull { it.key.equals(name, true) }?.value?.firstOrNull()
    }

    fun get(path: String) = send("GET", path, null)

    fun post(
        path: String,
        body: String? = "{}",
        csrf: String? = this.csrf,
        key: String? = UUID.randomUUID().toString(),
        origin: String? = this.origin,
    ) = send("POST", path, body, csrf, key, origin)

    fun delete(
        path: String,
        body: String,
    ) = send("DELETE", path, body, csrf)

    /** GET /api/v1/session, keeping its CSRF token */
    fun session(): Reply = get("/api/v1/session").also { if (it.status == 200) csrf = it.json.str("csrf") }

    fun send(
        method: String,
        path: String,
        body: String?,
        csrf: String? = null,
        key: String? = null,
        origin: String? = this.origin,
    ): Reply {
        val request =
            HttpRequest
                .newBuilder(URI(baseUrl + path))
                .method(method, body?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
                .apply {
                    if (body != null) header("Content-Type", "application/json")
                    if (cookies.isNotEmpty()) header("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
                    if (!csrf.isNullOrEmpty()) header("X-CSRF-Token", csrf)
                    if (key != null) header("Idempotency-Key", key)
                    if (origin != null) header("Origin", origin)
                }.build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        for (line in response.headers().allValues("set-cookie")) {
            val (name, value) = line.substringBefore(";").split("=", limit = 2)
            if (value.isEmpty()) cookies.remove(name) else cookies[name] = value
        }
        val reply = Reply(response.statusCode(), response.body(), response.headers().map())
        // a session's token changes whenever the session does
        if (reply.status in 200..299 && reply.text.startsWith("{") && "\"csrf\"" in reply.text) this.csrf = reply.json.str("csrf")
        return reply
    }
}

fun JsonElement.str(key: String) = jsonObject.getValue(key).jsonPrimitive.content
