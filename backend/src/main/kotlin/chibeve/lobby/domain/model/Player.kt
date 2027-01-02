package chibeve.lobby.domain.model

import java.util.UUID

internal data class Player(
    val id: UUID,
    val name: String,
    val ready: Boolean,
    val alcohol: Boolean,
    val online: Boolean,
    val points: Int,
    /** the id of their photo, if they have put one */
    val photo: UUID? = null,
)
