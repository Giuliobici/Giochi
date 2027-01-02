package chibeve.lobby.web.socket

import chibeve.identity.web.SessionCookie
import chibeve.lobby.infrastructure.LobbyModule
import chibeve.lobby.web.GuestCookie
import chibeve.lobby.web.body
import chibeve.lobby.web.lobbyCode
import chibeve.shared.domain.DomainError
import io.ktor.server.routing.Route
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.send
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * `WS /api/v1/lobbies/{code}/events`: the socket only talks, never listens.
 * Commands are HTTP, through the same checks as everything else; a frame from
 * the client closes the socket. Each frame is the whole snapshot as THIS
 * player may see it, `{protocolVersion, type, version, data}`.
 *
 * It reads again on a signal, at a round's deadline (so a timer runs out on
 * every phone without anybody pressing anything), and every 8 seconds when
 * idle — which also keeps the player online and checks they are still a member.
 */
internal fun Route.lobbyEvents(
    lobby: LobbyModule,
    origin: String,
    workers: CoroutineDispatcher,
    signals: LobbySignals,
) {
    webSocket("/{code}/events") {
        val code = call.lobbyCode()
        if (call.request.headers["Origin"] != origin || code == null) {
            close(CloseReason(1008, "Lobby access denied"))
            return@webSocket
        }
        val session = SessionCookie.read(call)
        val guest = GuestCookie.read(call, code)
        val receiver =
            launch {
                for (frame in incoming) {
                    close(CloseReason(1008, "Unexpected client message"))
                    break
                }
            }
        val updates = signals.subscribe(code)
        try {
            while (isActive) {
                val outcome =
                    try {
                        withContext(workers) { lobby.read.execute(code, session, guest) }
                    } catch (_: DomainError) {
                        close(CloseReason(1008, "Lobby access expired"))
                        break
                    }
                val version = requireNotNull(outcome.view).lobby.version
                send(Frame.Text("""{"protocolVersion":1,"type":"snapshot","version":$version,"data":${outcome.body()}}"""))
                val waitMs = outcome.deadline?.let { (it - System.currentTimeMillis()).coerceIn(1L, 8000L) } ?: 8000L
                withTimeoutOrNull(waitMs) { updates.receive() }
            }
        } finally {
            signals.unsubscribe(code, updates)
            receiver.cancel()
        }
    }
}
