package chibeve.app

import chibeve.platform.logging.Log
import kotlin.system.exitProcess

/** The process: configuration from the environment, a server, and a way to stop. */
fun main() {
    val config = ServerConfig.fromEnvironment()
    val server = ChibeveServer(config)

    Runtime.getRuntime().addShutdownHook(
        Thread {
            Log.info("sys.stop", mapOf("signal" to "SIGTERM"))
            server.stop()
        },
    )

    try {
        server.start(wait = true)
    } catch (err: Exception) {
        // The target goes in the line: a refused connection says nothing about WHERE it was refused.
        Log.exception("sys.start-failed", err, mapOf("db" to config.database.description))
        exitProcess(1)
    }
}
