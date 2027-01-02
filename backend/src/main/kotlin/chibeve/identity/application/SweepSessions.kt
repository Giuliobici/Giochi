package chibeve.identity.application

import chibeve.identity.domain.port.IdentityUnitOfWork

/**
 * Housekeeping, not a rule: an expired session or counter is ignored the
 * moment it is read whatever this does. What this adds is that the rows go.
 */
internal class SweepSessions(
    private val unit: IdentityUnitOfWork,
) {
    fun execute() = unit.transaction { cleanup() }
}
