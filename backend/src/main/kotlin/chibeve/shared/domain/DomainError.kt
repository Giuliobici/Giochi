package chibeve.shared.domain

/**
 * The shared kernel: the one thing every bounded context agrees on.
 *
 * A domain error is not an HTTP error. It carries a stable `code` the web
 * layer maps to a status (each context declares its own table, see
 * platform/web/DomainErrorResponses.kt), and a message already written for
 * the person who will read it — Italian, like every other user-facing text.
 * Routes never invent their own wording for a rule a domain owns.
 */
open class DomainError(
    val code: String,
    message: String,
) : RuntimeException(message)
