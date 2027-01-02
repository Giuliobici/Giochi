package chibeve.api

import chibeve.api.support.ApiServer
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The guards (CLAUDE.md, the page and API rules) and what is public, over HTTP. */
class PagesApiTest {
    private val server = ApiServer.start("pages")

    @AfterTest
    fun stop() = server.close()

    @Test
    fun `the account page sends a guest to the login, and back afterwards`() {
        val guest = server.client()
        val refused = guest.get("/account.html")
        assertEquals(302, refused.status)
        assertEquals("/login.html?next=%2Faccount.html", refused.header("Location"))

        guest.session()
        guest.post("/api/v1/auth/register", """{"username":"pagine","password":"fifteen digits and more"}""", key = null)
        assertEquals(200, guest.get("/account.html").status)
    }

    @Test
    fun `the home, the room, the login and the appearance are public`() {
        val guest = server.client()
        for (page in listOf("/", "/index.html", "/stanza.html", "/login.html", "/aspetto.html")) assertEquals(200, guest.get(page).status, page)
    }

    @Test
    fun `the API is default-deny, and an unknown path is a JSON 404 only for an account`() {
        val guest = server.client()
        assertEquals(401, guest.get("/api/v1/missing").status)
        guest.session()
        guest.post("/api/v1/auth/register", """{"username":"api-test","password":"fifteen digits and more"}""", key = null)
        val missing = guest.get("/api/v1/missing")
        assertEquals(404, missing.status)
        assertEquals("Non trovato", missing.json["error"].toString().trim('"'))
    }

    @Test
    fun `no private file is served, and health and version say little`() {
        val guest = server.client()
        for (path in listOf("/db/migrations/001_accounts.sql", "/.env", "/VERSION")) assertEquals(404, guest.get(path).status, path)
        val health = guest.get("/health")
        assertEquals(200, health.status)
        assertEquals("""{"status":"ok"}""", health.text)
        val version = guest.get("/api/version")
        assertEquals(200, version.status)
        assertTrue(version.json.keys == setOf("version"))
    }
}
