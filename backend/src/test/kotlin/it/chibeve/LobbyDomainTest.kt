package it.chibeve

import it.chibeve.lobby.domain.Intensity
import it.chibeve.lobby.domain.Lobby
import it.chibeve.lobby.domain.LobbyChange
import it.chibeve.lobby.domain.LobbyCommand
import it.chibeve.lobby.domain.LobbySettings
import it.chibeve.lobby.domain.LobbyStatus
import it.chibeve.lobby.domain.Mode
import it.chibeve.lobby.domain.Player
import it.chibeve.shared.domain.RuleViolation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.UUID

class LobbyDomainTest {
    private val host = Player(UUID.randomUUID(), "Host", ready = true, alcohol = false, online = true, points = 0)
    private val guest = host.copy(id = UUID.randomUUID(), name = "Guest")
    private val other = host.copy(id = UUID.randomUUID(), name = "Other")
    private val lobby =
        Lobby(
            UUID.randomUUID(),
            "ABC234",
            host.id,
            LobbyStatus.WAITING,
            LobbySettings(Mode.IMPOSTORE, Intensity.MEDIUM),
            1,
            0,
            listOf(host, guest, other),
        )

    @Test
    fun onlyHostCanStartAndEveryMemberMustBeReadyAndPresent() {
        assertEquals(LobbyChange.Start, lobby.decide(host.id, LobbyCommand.Start))
        assertThrows(RuleViolation::class.java) { lobby.decide(guest.id, LobbyCommand.Start) }
        assertThrows(RuleViolation::class.java) { lobby.copy(players = listOf(host, guest)).decide(host.id, LobbyCommand.Start) }
        assertThrows(RuleViolation::class.java) {
            lobby.copy(players = listOf(host, guest, other.copy(online = false))).decide(host.id, LobbyCommand.Start)
        }
        assertThrows(RuleViolation::class.java) {
            lobby.copy(players = listOf(host, guest, other.copy(ready = false))).decide(host.id, LobbyCommand.Start)
        }
    }

    @Test
    fun hostLeaseAndDeparturePreferPresentMembers() {
        assertNull(lobby.hostReplacement())
        val offline = lobby.copy(players = listOf(host.copy(online = false), guest.copy(online = false), other))
        assertEquals(other.id, offline.hostReplacement())
        assertEquals(LobbyChange.Remove(host.id, other.id), offline.decide(host.id, LobbyCommand.Leave))
        assertEquals(LobbyChange.Close, lobby.copy(players = listOf(host)).decide(host.id, LobbyCommand.Leave))
        assertThrows(RuleViolation::class.java) { lobby.decide(host.id, LobbyCommand.RemoveOffline(guest.id)) }
        assertEquals(LobbyChange.Remove(guest.id, host.id), offline.decide(host.id, LobbyCommand.RemoveOffline(guest.id)))
    }

    @Test
    fun capsRoomMembershipAndProtectsPhaseTransitions() {
        assertThrows(RuleViolation::class.java) {
            lobby.copy(players = List(10) { host.copy(id = UUID.randomUUID()) }).requireOpenForJoin()
        }
        assertThrows(RuleViolation::class.java) {
            lobby.copy(status = LobbyStatus.PLAYING).requireOpenForJoin()
        }
        assertThrows(RuleViolation::class.java) {
            lobby.copy(status = LobbyStatus.PLAYING).decide(host.id, LobbyCommand.Configure(lobby.settings))
        }
        assertEquals(LobbyChange.Again, lobby.copy(status = LobbyStatus.FINISHED).decide(host.id, LobbyCommand.Again))
        assertEquals("Marco", Lobby.playerName("  Marco  "))
        assertThrows(RuleViolation::class.java) { Lobby.playerName("x") }
    }
}
