package chibeve.platform.web

import io.ktor.http.ContentType
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.contentType
import io.ktor.server.request.receiveChannel
import io.ktor.utils.io.readBuffer
import kotlinx.io.readString

/** what reading a JSON body can come to, before anybody parses it */
sealed interface RequestBytes {
    data object NotJson : RequestBytes

    data object TooLarge : RequestBytes

    data class Text(
        val value: String,
    ) : RequestBytes
}

/**
 * The body, read at most [limit] bytes deep: a client that sends a megabyte
 * is refused after [limit] + 1, not buffered whole.
 */
suspend fun ApplicationCall.boundedJson(limit: Long = 8192): RequestBytes {
    if (!request.contentType().match(ContentType.Application.Json)) return RequestBytes.NotJson
    val raw = receiveChannel().readBuffer(limit + 1).readString()
    return if (raw.toByteArray().size > limit) RequestBytes.TooLarge else RequestBytes.Text(raw)
}
