package chibeve.identity.web.dto

import kotlinx.serialization.Serializable

/** `{field, error}`: which field of the form was refused, and what it needs */
@Serializable
internal class FieldHintView(
    val field: String,
    val error: String,
)
