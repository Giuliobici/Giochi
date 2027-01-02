package chibeve.lobby.domain.model

import java.util.UUID

/** a name at the table of a shared phone; `id` when they were already sitting at it */
internal data class LocalSeat(
    val id: UUID?,
    val name: String,
)
