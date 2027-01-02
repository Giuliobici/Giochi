package chibeve.identity.domain.model

/** 15 to 128 characters for a new password (length is what makes one strong); any attempt up to 128 */
internal object PasswordPolicy {
    fun validNew(value: String): Boolean = value.codePointCount(0, value.length) in 15..128

    fun validAttempt(value: String): Boolean = value.codePointCount(0, value.length) in 1..128
}
