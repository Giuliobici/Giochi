package chibeve.app

import chibeve.identity.infrastructure.IdentityModule
import chibeve.lobby.infrastructure.LobbyModule
import chibeve.platform.logging.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Housekeeping, not rules: an expired session or lobby is refused the moment
 * it is read whatever this does. What this adds is that the rows go — expired
 * sessions and counters every ten minutes, idle lobbies every minute.
 */
internal class Housekeeping(
    private val identity: IdentityModule,
    private val lobby: LobbyModule,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        every(600_000, "auth.sweep-failed", immediately = true) { identity.sweep.execute() }
        every(60_000, "lobby.sweep-failed") { lobby.sweep.execute() }
    }

    fun stop() = scope.cancel()

    private fun every(
        millis: Long,
        failure: String,
        immediately: Boolean = false,
        work: () -> Unit,
    ) {
        scope.launch {
            if (!immediately) delay(millis)
            while (isActive) {
                try {
                    work()
                } catch (err: Exception) {
                    Log.warn(failure, mapOf("err" to err.javaClass.simpleName))
                }
                delay(millis)
            }
        }
    }
}
