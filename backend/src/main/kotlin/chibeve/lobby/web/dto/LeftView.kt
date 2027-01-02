package chibeve.lobby.web.dto

import kotlinx.serialization.Serializable

/** `{"left": true}`: the answer to whoever has just left (or closed) a lobby */
@Serializable
internal class LeftView(
    val left: Boolean = true,
)
