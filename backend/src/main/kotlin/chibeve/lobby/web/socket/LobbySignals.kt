package chibeve.lobby.web.socket

import kotlinx.coroutines.channels.Channel

/**
 * "This lobby changed", to every socket open on it. Signals carry no player
 * data: each socket reads its own view again. A slow socket needs only the
 * latest committed version, hence CONFLATED. One instance of the server is
 * assumed: the subscribers live in memory.
 */
internal class LobbySignals {
    private val rooms = mutableMapOf<String, MutableSet<Channel<Unit>>>()

    @Synchronized
    fun subscribe(code: String): Channel<Unit> {
        val updates = Channel<Unit>(Channel.CONFLATED)
        rooms.getOrPut(code) { mutableSetOf() }.add(updates)
        return updates
    }

    @Synchronized
    fun changed(code: String) {
        rooms[code]?.forEach { it.trySend(Unit) }
    }

    @Synchronized
    fun unsubscribe(
        code: String,
        updates: Channel<Unit>,
    ) {
        val subscribers = rooms[code] ?: return
        subscribers.remove(updates)
        updates.close()
        if (subscribers.isEmpty()) rooms.remove(code)
    }
}
