package chibeve.api

import chibeve.api.support.ApiServer
import chibeve.api.support.Browser
import chibeve.api.support.str
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Sessions, registration and passwords over HTTP: the protocol of 0.26, unchanged. */
class AccountApiTest {
    private val server = ApiServer.start("accounts")

    @AfterTest
    fun stop() = server.close()

    private val fields = """{"username":"Tester","password":"fifteen digits and more"}"""

    private fun Browser.act(
        action: String,
        body: String = fields,
    ) = if (action == "delete") delete("/api/v1/account", body) else post("/api/v1/auth/$action", body, key = null)

    @Test
    fun `registers at once, and every change of who the session is rotates it`() {
        val guest = server.client().apply { session() }
        assertEquals(401, guest.act("login").status)
        val guestCookie = guest.cookies["__Host-chibeve"]
        val guestCsrf = guest.csrf
        val member = guest.act("register")
        assertEquals(201, member.status)
        assertEquals("tester", member.json.str("username"))
        assertNotEquals(guestCookie, guest.cookies["__Host-chibeve"])
        assertEquals("tester", guest.session().json.str("username"))

        // the old guest session is gone
        val stale = server.client().apply { cookies["__Host-chibeve"] = guestCookie!!; csrf = guestCsrf }
        assertEquals(403, stale.act("logout", "{}").status)

        val fresh = server.client().apply { session() }
        assertEquals(409, fresh.act("register").status)
        val invalid = fresh.act("register", """{"username":"tester@example.invalid","password":"fifteen digits and more"}""")
        assertEquals(400, invalid.status)
        assertEquals(setOf("field", "error"), invalid.json.keys)
        assertEquals("username", invalid.json.str("field"))
        assertEquals(200, fresh.act("login", fields.replace("Tester", "TESTER")).status)

        assertEquals(401, guest.act("change-password", """{"password":"wrong","newPassword":"another strong password"}""").status)
        val before = guest.cookies["__Host-chibeve"]
        assertEquals(200, guest.act("change-password", """{"password":"fifteen digits and more","newPassword":"another strong password"}""").status)
        assertNotEquals(before, guest.cookies["__Host-chibeve"])
        // every other session of the account is signed out
        assertEquals(403, fresh.act("logout", "{}").status)

        val again = server.client().apply { session() }
        assertEquals(401, again.act("login").status)
        assertEquals(200, again.act("login", """{"username":"tester","password":"another strong password"}""").status)
        assertEquals(401, again.act("delete", """{"password":"wrong"}""").status)
        assertEquals(200, again.act("delete", """{"password":"another strong password"}""").status)
        assertEquals(null, again.cookies["__Host-chibeve"])
        assertEquals(403, guest.act("logout", "{}").status)
        assertEquals(401, server.client().apply { session() }.act("login", """{"username":"tester","password":"another strong password"}""").status)
    }

    @Test
    fun `requires the CSRF token and the Origin, and slows a guesser down`() {
        val guest = server.client().apply { session() }
        val data = """{"username":"unknown","password":"wrong password"}"""
        assertEquals(403, guest.post("/api/v1/auth/login", data, csrf = "wrong", key = null).status)
        assertEquals(403, guest.post("/api/v1/auth/login", data, key = null, origin = "https://evil.example").status)
        assertEquals(415, guest.send("POST", "/api/v1/auth/login", null, guest.csrf).status)
        assertEquals("{}", guest.act("login", data).text)
        repeat(8) { attempt ->
            assertEquals(if (attempt < 7) 401 else 429, guest.act("login", data).status)
        }
    }

    @Test
    fun `two registrations of one name at once make one account`() {
        val browsers = (1..4).map { server.client().apply { session() } }
        val executor = Executors.newFixedThreadPool(4)
        try {
            val results =
                executor
                    .invokeAll(browsers.map { b -> Callable { b.act("register", """{"username":"same-user","password":"a very long password"}""").status } })
                    .map { it.get() }
            assertEquals(1, results.count { it == 201 })
            assertEquals(3, results.count { it == 409 })
        } finally {
            executor.shutdownNow()
        }
        val count = server.sql { c -> c.createStatement().executeQuery("select count(*) from accounts where username='same-user'").use { it.next(); it.getInt(1) } }
        assertEquals(1, count)
    }

    @Test
    fun `a new password is stored as scrypt`() {
        val guest = server.client().apply { session() }
        assertEquals(201, guest.act("register").status)
        val hash = server.sql { c -> c.createStatement().executeQuery("select password_hash from accounts").use { it.next(); it.getString(1) } }
        assertTrue(hash.startsWith("scrypt$"), hash)
    }
}
