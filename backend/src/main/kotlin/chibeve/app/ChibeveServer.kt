package chibeve.app

import chibeve.identity.infrastructure.IdentityModule
import chibeve.lobby.infrastructure.LobbyModule
import chibeve.platform.db.Database
import chibeve.platform.db.Migrations
import chibeve.platform.logging.Log
import chibeve.platform.time.SystemClock
import chibeve.platform.version.AppVersion
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import kotlinx.coroutines.runBlocking

/**
 * Startup, in the order it has to happen: the database first (migrations, or
 * fail loudly), then the contexts, then the server. Nothing listens until the
 * schema is one this code understands.
 */
class ChibeveServer(
    private val config: ServerConfig,
) {
    private val database = Database(config.database)
    private lateinit var server: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>
    private lateinit var housekeeping: Housekeeping

    /** the port it is listening on — the one it was given, or the free one it picked */
    val port: Int
        get() = runBlocking { server.engine.resolvedConnectors().first().port }

    fun start(wait: Boolean = false): ChibeveServer {
        Migrations.run(database, config.migrationsDir)

        val identity = IdentityModule.on(database)
        val lobby = LobbyModule.on(database, SystemClock)
        server =
            embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
                chibeve(identity, lobby, { database.ready() }, config.origin, config.staticDir)
            }
        housekeeping = Housekeeping(identity, lobby).also { it.start() }

        server.start(wait = false)
        Log.info("sys.start", mapOf("port" to port, "db" to config.database.description, "version" to AppVersion.current, "jvm" to System.getProperty("java.version")))
        if (wait) Thread.currentThread().join()
        return this
    }

    fun stop() {
        if (::housekeeping.isInitialized) housekeeping.stop()
        if (::server.isInitialized) server.stop(200, 2000)
        database.close()
    }
}
