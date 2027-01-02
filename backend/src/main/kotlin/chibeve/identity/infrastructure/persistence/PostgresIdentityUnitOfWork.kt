package chibeve.identity.infrastructure.persistence

import chibeve.identity.domain.port.IdentityStore
import chibeve.identity.domain.port.IdentityUnitOfWork
import chibeve.platform.db.Database

/** one connection and one transaction per call on an account */
internal class PostgresIdentityUnitOfWork(
    private val database: Database,
) : IdentityUnitOfWork {
    override fun <T> transaction(block: IdentityStore.() -> T): T = database.transaction { PostgresIdentityStore(it).block() }
}
