package chibeve.lobby

import chibeve.game.domain.model.Intensity
import chibeve.lobby.domain.model.Lobby
import chibeve.lobby.domain.model.LobbyChange
import chibeve.lobby.domain.model.LobbyCommand
import chibeve.lobby.domain.model.LobbySettings
import chibeve.lobby.domain.model.LobbyStatus
import chibeve.game.domain.model.Mode
import chibeve.lobby.domain.model.Player
import chibeve.shared.domain.DomainError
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
        assertThrows(DomainError::class.java) { lobby.decide(guest.id, LobbyCommand.Start) }
        assertThrows(DomainError::class.java) { lobby.copy(players = listOf(host, guest)).decide(host.id, LobbyCommand.Start) }
        assertThrows(DomainError::class.java) {
            lobby.copy(players = listOf(host, guest, other.copy(online = false))).decide(host.id, LobbyCommand.Start)
        }
        assertThrows(DomainError::class.java) {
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
        assertThrows(DomainError::class.java) { lobby.decide(host.id, LobbyCommand.RemoveOffline(guest.id)) }
        assertEquals(LobbyChange.Remove(guest.id, host.id), offline.decide(host.id, LobbyCommand.RemoveOffline(guest.id)))
    }

    @Test
    fun capsRoomMembershipAndProtectsPhaseTransitions() {
        assertThrows(DomainError::class.java) {
            lobby.copy(players = List(10) { host.copy(id = UUID.randomUUID()) }).requireOpenForJoin()
        }
        assertThrows(DomainError::class.java) {
            lobby.copy(status = LobbyStatus.PLAYING).requireOpenForJoin()
        }
        assertThrows(DomainError::class.java) {
            lobby.copy(status = LobbyStatus.PLAYING).decide(host.id, LobbyCommand.Configure(lobby.settings))
        }
        assertEquals(LobbyChange.Again, lobby.copy(status = LobbyStatus.FINISHED).decide(host.id, LobbyCommand.Again))
        assertEquals("Marco", Lobby.playerName("  Marco  "))
        assertThrows(DomainError::class.java) { Lobby.playerName("x") }
    }

    @Test
    fun aRoundIsDroppedByMoreThanHalfOfWhoIsThere() {
        val fourth = host.copy(id = UUID.randomUUID(), name = "Fourth")
        val playing = lobby.copy(status = LobbyStatus.PLAYING, players = lobby.players + fourth)
        assertEquals(3, playing.skipsNeeded)
        assertEquals(LobbyChange.Skip(setOf(guest.id), false), playing.decide(guest.id, LobbyCommand.Skip))
        val two = playing.copy(skips = setOf(guest.id, other.id))
        assertEquals(LobbyChange.Skip(setOf(guest.id, other.id, host.id), true), two.decide(host.id, LobbyCommand.Skip))
        // asked again, it is taken back
        assertEquals(LobbyChange.Skip(setOf(other.id), false), two.decide(guest.id, LobbyCommand.Skip))
        // half is not a majority, and the absent neither vote nor count
        val absent = two.copy(players = listOf(host, guest, other.copy(online = false), fourth.copy(online = false)))
        assertEquals(2, absent.skipsNeeded)
        assertEquals(false, (absent.copy(skips = setOf(other.id)).decide(host.id, LobbyCommand.Skip) as LobbyChange.Skip).passed)
        assertEquals(true, (absent.decide(host.id, LobbyCommand.Skip) as LobbyChange.Skip).passed)
        assertEquals(true, (playing.copy(shared = true).decide(host.id, LobbyCommand.Skip) as LobbyChange.Skip).passed)
        assertThrows(DomainError::class.java) { lobby.decide(host.id, LobbyCommand.Skip) }
    }

    @Test
    fun onlyTheHostArrangesTheSeatsAndNobodyIsLeftStanding() {
        val order = listOf(other.id, host.id, guest.id)
        assertEquals(LobbyChange.Seats(order), lobby.decide(host.id, LobbyCommand.Seats(order)))
        assertThrows(DomainError::class.java) { lobby.decide(guest.id, LobbyCommand.Seats(order)) }
        assertThrows(DomainError::class.java) { lobby.decide(host.id, LobbyCommand.Seats(order.drop(1))) }
        assertThrows(DomainError::class.java) { lobby.decide(host.id, LobbyCommand.Seats(listOf(other.id, other.id, host.id))) }
    }
}
