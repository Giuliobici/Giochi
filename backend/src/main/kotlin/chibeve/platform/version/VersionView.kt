package chibeve.platform.version

import kotlinx.serialization.Serializable

/** `{ version }` */
@Serializable
data class VersionView(
    val version: String,
)
