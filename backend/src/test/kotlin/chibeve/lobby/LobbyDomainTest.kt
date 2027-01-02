package chibeve.lobby

import chibeve.game.domain.model.Intensity
import chibeve.lobby.domain.model.Lobby
import chibeve.lobby.domain.model.LobbyChange
import chibeve.lobby.domain.model.LobbyCommand
import chibeve.lobby.domain.model.LobbySettings
import chibeve.lobby.domain.model.LobbyStatus
import chibeve.game.domain.model.Mode
import chibeve.lobby.domain.model.LocalSeat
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
        assertEquals(LobbyChange.Again(lobby.settings), lobby.copy(status = LobbyStatus.FINISHED).decide(host.id, LobbyCommand.Again))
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

    @Test
    fun theHostSendsAnybodyAwayAtAnyTimeAndNobodyElseDoes() {
        for (status in LobbyStatus.entries) {
            val room = lobby.copy(status = status)
            assertEquals(LobbyChange.Remove(guest.id, host.id), room.decide(host.id, LobbyCommand.Remove(guest.id)))
            assertThrows(DomainError::class.java) { room.decide(guest.id, LobbyCommand.Remove(other.id)) }
            assertThrows(DomainError::class.java) { room.decide(host.id, LobbyCommand.Remove(host.id)) }
            // on one phone the host is a name like the others, and the phone stays
            assertEquals(LobbyChange.TakeOver(host.id, guest.id), room.copy(shared = true).decide(host.id, LobbyCommand.Remove(host.id)))
        }
    }

    @Test
    fun theNamesRoundOnePhoneAreOneListAndTheHostIsOneOfThem() {
        val alone = lobby.copy(players = listOf(host))
        val names = listOf("Tina", " Luca ", "Bea").map { LocalSeat(null, it) }
        assertEquals(listOf(LocalSeat(host.id, "Tina"), LocalSeat(null, "Luca"), LocalSeat(null, "Bea")), alone.checkTable(host.id, names))
        assertThrows(DomainError::class.java) { alone.checkTable(host.id, names.drop(1)) }
        assertThrows(DomainError::class.java) { alone.checkTable(host.id, names + LocalSeat(null, "tina")) }
        // others are already in, each on their own phone
        assertThrows(DomainError::class.java) { lobby.checkTable(host.id, names) }
        val shared = lobby.copy(shared = true)
        val back = listOf(LocalSeat(other.id, "Other"), LocalSeat(host.id, "Host"), LocalSeat(UUID.randomUUID(), "Nuova"))
        assertEquals(listOf(other.id, host.id, null), shared.checkTable(host.id, back).map { it.id })
        // one id is one person, and the host's row goes to a new name when theirs is gone
        assertEquals(listOf(other.id, host.id, null), shared.checkTable(host.id, listOf("A1", "B1", "C1").map { LocalSeat(other.id, it) }).map { it.id })
    }

    @Test
    fun gamesComeInOrderOrAtRandomWithoutRepeating() {
        val picked = listOf(Mode.STIMA, Mode.BOMBA, Mode.ETA, Mode.BLUFF)
        val ordered = LobbySettings(Mode.STIMA, Intensity.MEDIUM, picked)
        assertEquals(ordered, ordered.opening())
        assertEquals(picked + picked, generateSequence(ordered) { it.next() }.take(8).map { it.mode }.toList())
        val random = ordered.copy(random = true)
        val evening = generateSequence(random.opening()) { it.next() }.take(200).toList()
        assertEquals(setOf(picked.toSet()), evening.map { it.rotation.toSet() }.toSet())
        assertEquals(evening.map { it.mode }, evening.map { it.rotation.first() })
        assertEquals(0, evening.zipWithNext().count { (a, b) -> a.mode == b.mode })
        assertEquals(true, evening.map { it.mode } != generateSequence(ordered) { it.next() }.take(200).map { it.mode }.toList())
        assertEquals(Mode.STIMA, random.copy(rotation = listOf(Mode.STIMA)).next().mode)
    }
}
