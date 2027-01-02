package chibeve.api

import chibeve.api.support.ApiServer
import chibeve.api.support.ThrowawayPostgres
import chibeve.api.support.str
import chibeve.platform.security.Tokens
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A database as 0.26 left it in production: migrated by Flyway (to V5 here,
 * to prove the rest is applied after the adoption), with an account from the
 * email era whose password is a Spring Argon2 hash, a live session and a
 * lobby. The new server must take it over without losing any of it.
 */
class LegacyDataApiTest {
    // Spring Security 7.2.1's Argon2PasswordEncoder(16, 32, 1, 19456, 2), made once
    private val legacyHash = "\$argon2id\$v=19\$m=19456,t=2,p=1\$P37gGEZMEUGzXBG3/9/dnA\$a6A7dYibUaq5cWKMEajJ+0bt/M1EQTBaez3+vXYCjdg"
    private val password = "legacy password unchanged"

    @Test
    fun `a Flyway database is adopted, and an Argon2 account signs in and moves to scrypt`() {
        val database = ThrowawayPostgres.freshDatabase("legacy")
        val account = UUID.randomUUID()
        val lobby = UUID.randomUUID()
        val seat = UUID.randomUUID()
        val session = "test-legacy-session"
        ApiServer.sql(database) { c ->
            c.createStatement().use { st ->
                st.execute(
                    """create table flyway_schema_history (installed_rank int primary key, version varchar(50), description varchar(200) not null,
                       type varchar(20) not null, script varchar(1000) not null, checksum int, installed_by varchar(100) not null,
                       installed_on timestamp not null default now(), execution_time int not null, success boolean not null)""",
                )
                val files = ApiServer.migrations.listFiles()!!.filter { it.name.endsWith(".sql") }.sortedBy { it.name }.take(5)
                files.forEachIndexed { i, file: File ->
                    st.execute(file.readText())
                    val version = i + 1
                    st.execute("insert into flyway_schema_history values ($version, '$version', 'x', 'SQL', 'V${version}__x.sql', 0, 'test', now(), 1, true)")
                }
                // a failed attempt at 6 that Flyway would retry: not adopted
                st.execute("insert into flyway_schema_history values (6, '6', 'x', 'SQL', 'V6__x.sql', 0, 'test', now(), 1, false)")
            }
            c.prepareStatement("insert into accounts(id, email, password_hash, verified_at) values (?, 'legacy@example.invalid', ?, now())").use {
                it.setObject(1, account)
                it.setString(2, legacyHash)
                it.executeUpdate()
            }
            c.prepareStatement("insert into sessions values (?, 'legacy-csrf', ?, now()+interval '7 days')").use {
                it.setString(1, Tokens.digest(session))
                it.setObject(2, account)
                it.executeUpdate()
            }
            c.prepareStatement("insert into lobbies(id, code) values (?, 'ABC234')").use {
                it.setObject(1, lobby)
                it.executeUpdate()
            }
            c.prepareStatement("insert into lobby_players(id, lobby_id, account_id, display_name) values (?, ?, ?, 'legacy')").use {
                it.setObject(1, seat)
                it.setObject(2, lobby)
                it.setObject(3, account)
                it.executeUpdate()
            }
            c.prepareStatement("update lobbies set host_player_id=? where id=?").use {
                it.setObject(1, seat)
                it.setObject(2, lobby)
                it.executeUpdate()
            }
        }

        ApiServer.start(database).use { server ->
            val applied = server.sql { c -> c.createStatement().executeQuery("select version from schema_migrations order by version").use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } } }
            assertEquals(ApiServer.migrations.listFiles()!!.filter { it.name.endsWith(".sql") }.map { it.name }.sorted(), applied)

            val returning = server.client().apply { cookies["__Host-chibeve"] = session }
            val restored = returning.session()
            assertEquals("legacy@example.invalid", restored.json.str("username"))
            assertEquals("legacy-csrf", restored.json.str("csrf"))
            val seen = returning.get("/api/v1/lobbies/ABC234")
            assertEquals(200, seen.status)

            val fresh = server.client().apply { session() }
            val signedIn = fresh.post("/api/v1/auth/login", """{"username":"legacy@example.invalid","password":"$password"}""", key = null)
            assertEquals(200, signedIn.status)
            val hash = server.sql { c -> c.createStatement().executeQuery("select id, password_hash from accounts").use { it.next(); it.getObject(1, UUID::class.java) to it.getString(2) } }
            assertEquals(account, hash.first)
            assertTrue(hash.second.startsWith("scrypt$"), hash.second)

            // and the scrypt hash works the next time
            val later = server.client().apply { session() }
            assertEquals(200, later.post("/api/v1/auth/login", """{"username":"legacy@example.invalid","password":"$password"}""", key = null).status)
        }

        // a restart applies nothing twice
        ApiServer.start(database).use { server ->
            assertEquals(200, server.client().get("/health").status)
        }
    }
}
