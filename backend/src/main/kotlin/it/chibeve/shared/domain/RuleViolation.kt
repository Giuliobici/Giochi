package it.chibeve.shared.domain

internal enum class Failure {
    INVALID,
    FORBIDDEN,
    NOT_FOUND,
    CONFLICT,
}

internal class RuleViolation(
    val failure: Failure,
    message: String,
) : IllegalArgumentException(message)
