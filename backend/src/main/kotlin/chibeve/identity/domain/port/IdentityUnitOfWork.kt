package chibeve.identity.domain.port

/** a transaction over the account tables: committed as a whole, or rolled back as a whole */
internal interface IdentityUnitOfWork {
    fun <T> transaction(block: IdentityStore.() -> T): T
}
