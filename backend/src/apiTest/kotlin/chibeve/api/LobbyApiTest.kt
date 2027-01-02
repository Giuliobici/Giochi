package chibeve.api

import chibeve.api.support.ApiServer
import chibeve.api.support.Browser
import chibeve.api.support.str
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The lobby protocol v1 over HTTP and the socket: who may do what, once, and what each one sees. */
class LobbyApiTest {
    private val server = ApiServer.start("lobbies")

    @AfterTest
    fun stop() = server.close()

    private fun host(name: String): Pair<Browser, String> {
        val host = server.client().apply { session() }
        assertEquals(201, host.post("/api/v1/auth/register", """{"username":"$name","password":"fifteen digits and more"}""", key = null).status)
        val created = host.post("/api/v1/lobbies", null, key = null)
        assertEquals(201, created.status)
        return host to created.json["lobby"]!!.str("code")
    }

    private fun JsonObject.own() = getValue("players").jsonArray.single { it.jsonObject.str("self") == "true" }.jsonObject

    private fun Browser.join(
        code: String,
        name: String,
        alcohol: Boolean = false,
    ) = post("/api/v1/lobbies/$code/join", """{"name":"$name","alcohol":$alcohol}""", csrf = null, key = null)

    private fun Browser.command(
        code: String,
        action: String,
        body: String = "{}",
        key: String = UUID.randomUUID().toString(),
    ): Browser.Reply {
        val token = get("/api/v1/lobbies/$code").json.own().str("csrfToken")
        return post("/api/v1/lobbies/$code/$action", body, csrf = token, key = key)
    }

    @Test
    fun `three ready players start a round, guests keep their own credentials, and a command counts once`() {
        val (host, code) = host("lobby")
        val first = server.client()
        val second = server.client()
        val joined = first.join(code, "Guest One")
        assertEquals(201, joined.status)
        assertTrue(first.cookies.keys.any { it == "__Host-chibeve-guest-$code" })
        assertEquals(201, second.join(code, "Guest Two", alcohol = true).status)

        // a reload never seats anybody twice
        val again = first.join(code, "Guest One")
        assertEquals(200, again.status)
        assertEquals(3, again.json.getValue("players").jsonArray.size)
        // only the reader's own row carries a token
        assertEquals(1, again.json.getValue("players").jsonArray.count { "csrfToken" in it.jsonObject })

        assertEquals(400, first.command(code, "ready", """{"ready":{}}""").status)
        assertEquals(409, host.command(code, "start").status)

        for (guest in listOf(first, second)) {
            val key = UUID.randomUUID().toString()
            assertEquals(200, guest.command(code, "ready", """{"ready":true}""", key).status)
            // the same command id again: answered, not applied
            assertEquals(200, guest.command(code, "ready", """{"ready":false}""", key).status)
            assertEquals("true", guest.get("/api/v1/lobbies/$code").json.own().str("ready"))
        }
        val started = host.command(code, "start")
        assertEquals(200, started.status)
        assertEquals("playing", started.json["lobby"]!!.str("status"))
        // Impostore: everybody has a role, and the impostor has no word
        val views = listOf(host, first, second).map { it.get("/api/v1/lobbies/$code").json.getValue("game").jsonObject }
        assertEquals(1, views.count { it.str("role") == "impostor" })
        assertTrue(views.filter { it.str("role") == "impostor" }.all { "word" !in it })

        assertEquals("""{"left":true}""", host.command(code, "leave").text)
        assertEquals("true", first.get("/api/v1/lobbies/$code").json.own().str("host"))

        server.sql { c -> c.prepareStatement("update lobbies set expires_at=now()-interval '1 second' where code=?").use { it.setString(1, code); it.executeUpdate() } }
        assertEquals(404, first.get("/api/v1/lobbies/$code").status)
    }

    @Test
    fun `an absent host hands over to a member who is online`() {
        val (host, code) = host("absent")
        val guest = server.client()
        guest.join(code, "Guest")
        val hostId = host.get("/api/v1/lobbies/$code").json.own().str("id")
        server.sql { c -> c.prepareStatement("update lobby_players set last_seen_at=now()-interval '1 minute' where id=?::uuid").use { it.setString(1, hostId); it.executeUpdate() } }
        assertEquals("true", guest.get("/api/v1/lobbies/$code").json.own().str("host"))
        assertEquals(200, guest.command(code, "transfer", """{"playerId":"$hostId"}""").status)
    }

    @Test
    fun `refusals say why, in the player's words`() {
        val (host, code) = host("refusals")
        val outsider = server.client()
        assertEquals(403, outsider.get("/api/v1/lobbies/$code").status)
        assertEquals("Non fai parte di questa lobby.", outsider.get("/api/v1/lobbies/$code").json.str("error"))
        assertEquals(404, outsider.get("/api/v1/lobbies/ABC").status)
        assertEquals(403, outsider.post("/api/v1/lobbies/$code/join", """{"name":"X","alcohol":false}""", origin = "https://evil.example").status)
        assertEquals(400, outsider.join(code, "X").status)
        assertEquals("Inserisci un nome da 2 a 20 caratteri.", outsider.join(code, "X").json.str("error"))
        assertEquals(415, host.send("POST", "/api/v1/lobbies/$code/ready", null, "x", UUID.randomUUID().toString()).status)
        assertEquals(400, host.post("/api/v1/lobbies/$code/ready", """{"ready":true}""", key = null).status)
        assertEquals(404, host.command(code, "dance").status)
    }

    @Test
    fun `concurrent joins never seat more than ten`() {
        val (_, code) = host("capacity")
        val executor = Executors.newFixedThreadPool(15)
        try {
            val results = executor.invokeAll((1..15).map { i -> Callable { server.client().join(code, "Guest $i").status } }).map { it.get() }
            assertEquals(9, results.count { it == 201 })
            assertEquals(6, results.count { it == 409 })
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `the socket speaks snapshots of the reader's own view, and hangs up on a stranger`() {
        val (host, code) = host("socket")
        val frame = CompletableFuture<String>()
        val closed = CompletableFuture<Int>()
        val listener =
            object : WebSocket.Listener {
                private val text = StringBuilder()

                override fun onText(
                    socket: WebSocket,
                    data: CharSequence,
                    last: Boolean,
                ): CompletionStage<*>? {
                    text.append(data)
                    if (last) frame.complete(text.toString())
                    socket.request(1)
                    return null
                }

                override fun onClose(
                    socket: WebSocket,
                    status: Int,
                    reason: String,
                ): CompletionStage<*>? {
                    closed.complete(status)
                    return null
                }
            }
        fun open(browser: Browser) =
            HttpClient
                .newHttpClient()
                .newWebSocketBuilder()
                .header("Origin", ApiServer.ORIGIN)
                .apply { if (browser.cookies.isNotEmpty()) header("Cookie", browser.cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }) }
                .buildAsync(URI(server.baseUrl.replace("http", "ws") + "/api/v1/lobbies/$code/events"), listener)
                .get(5, TimeUnit.SECONDS)

        val socket = open(host)
        val envelope = Json.parseToJsonElement(frame.get(5, TimeUnit.SECONDS)).jsonObject
        assertEquals(1, envelope["protocolVersion"]!!.jsonPrimitive.content.toInt())
        assertEquals("snapshot", envelope.str("type"))
        assertEquals(envelope.str("version"), envelope["data"]!!.jsonObject["lobby"]!!.str("version"))
        socket.abort()

        open(server.client())
        assertEquals(1008, closed.get(5, TimeUnit.SECONDS))
    }
}
