package chibeve.lobby.web.dto

import chibeve.game.domain.model.Panel
import kotlinx.serialization.Serializable

/**
 * `panel`: the card of every other mode. `{<player id>}` inside a text is a
 * player the page puts a name to; `options` are opaque keys and their labels.
 */
@Serializable
internal class PanelView(
    val prompt: String,
    val hint: String,
    val token: String,
    val finished: Boolean,
    val secret: String? = null,
    val source: String? = null,
    val input: String? = null,
    val options: Map<String, String>,
    val lines: Map<String, String>,
    val penalties: List<String>,
    val winners: List<String>,
    val turn: String? = null,
) {
    companion object {
        fun of(panel: Panel) =
            PanelView(
                prompt = panel.prompt,
                hint = panel.hint,
                token = panel.token,
                finished = panel.finished,
                secret = panel.secret,
                source = panel.source,
                input = panel.input,
                options = panel.options,
                lines = panel.lines.mapKeys { it.key.toString() },
                penalties = panel.penalties.map { it.toString() },
                winners = panel.winners.map { it.toString() },
                turn = panel.turn?.toString(),
            )
    }
}
