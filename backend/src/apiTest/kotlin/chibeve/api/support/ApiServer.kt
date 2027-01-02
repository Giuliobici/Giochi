package chibeve.api.support

import chibeve.app.ChibeveServer
import chibeve.app.ServerConfig
import chibeve.platform.db.DatabaseTarget
import java.io.File
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager

/**
 * The real server, started by the same code main() runs — migrations first,
 * then the contexts, then Netty on a free port — against a database of its
 * own. The pages are stand-ins written here (one line each): the guards are
 * what is tested, not the pages, and the suite runs without a frontend build.
 */
class ApiServer private constructor(
    private val server: ChibeveServer,
    val database: DatabaseTarget,
) : AutoCloseable {
    val baseUrl = "http://127.0.0.1:${server.port}"

    fun client() = Browser(baseUrl, ORIGIN)

    override fun close() = server.stop()

    companion object {
        const val ORIGIN = "http://localhost:8080"
        val root = File(System.getProperty("chibeve.root") ?: "..")
        val migrations = File(root, "db/migrations")
        val pages = listOf("index.html", "stanza.html", "login.html", "account.html", "aspetto.html")

        private val staticDir: File by lazy {
            Files.createTempDirectory("chibeve-pages").toFile().also { dir ->
                for (page in pages) File(dir, page).writeText("<!doctype html><title>$page</title>")
                dir.deleteOnExit()
            }
        }

        fun start(database: DatabaseTarget): ApiServer {
            val config = ServerConfig(port = 0, database = database, origin = ORIGIN, staticDir = staticDir, migrationsDir = migrations)
            return ApiServer(ChibeveServer(config).start(), database)
        }

        fun start(label: String) = start(ThrowawayPostgres.freshDatabase(label))

        fun <T> sql(
            database: DatabaseTarget,
            work: (Connection) -> T,
        ): T = DriverManager.getConnection(database.jdbcUrl, database.user, database.password).use(work)
    }

    /** a query of our own, to assert on rows the API deliberately does not expose */
    fun <T> sql(work: (Connection) -> T): T = sql(database, work)
}
