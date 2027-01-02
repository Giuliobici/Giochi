package chibeve.identity.web.dto

import kotlinx.serialization.Serializable

/** `{csrf, username}`: the session's CSRF token, and its username ("" for a guest) */
@Serializable
internal class SessionView(
    val csrf: String,
    val username: String,
)
