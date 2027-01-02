package chibeve.identity.domain.model

/**
 * What a page or an API may ask of whoever calls it. Asked for by name, never
 * by checking who somebody is: the day a role appears, this changes and no
 * route does.
 */
internal enum class Permission {
    /** a signed-in account (not a guest) */
    ACCOUNT,
}
