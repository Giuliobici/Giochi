package chibeve.platform.time

import chibeve.shared.domain.Clock
import java.time.Instant

/** the real clock, for production */
object SystemClock : Clock {
    override fun now(): Instant = Instant.now()
}
