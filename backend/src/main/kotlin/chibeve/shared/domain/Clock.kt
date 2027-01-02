package chibeve.shared.domain

import java.time.Instant

/**
 * What time it is, as a port: the use cases ask this and never
 * `Instant.now()`, so a test can decide when "now" is.
 */
fun interface Clock {
    fun now(): Instant
}
