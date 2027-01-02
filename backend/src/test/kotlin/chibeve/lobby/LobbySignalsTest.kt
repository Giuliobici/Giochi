package chibeve.lobby

import chibeve.lobby.web.socket.LobbySignals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LobbySignalsTest {
    @Test fun coalescesBurstsWithoutCrossingRooms() {
        val bus = LobbySignals()
        val one = bus.subscribe("one")
        val two = bus.subscribe("two")
        repeat(100) { bus.changed("one") }
        assertTrue(one.tryReceive().isSuccess)
        assertTrue(one.tryReceive().isFailure)
        assertTrue(two.tryReceive().isFailure)
        bus.unsubscribe("one", one)
        bus.changed("one")
        assertTrue(one.tryReceive().isClosed)
    }
}
