package it.chibeve.lobby

import kotlinx.coroutines.channels.Channel

// Signals carry no player data. A slow socket needs only the latest committed version.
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
