package chibeve.identity.web.guard

import chibeve.identity.domain.model.Permission

/**
 * Which page needs which permission. A table and not checks scattered through
 * the pages, because that is what makes it reviewable: everything not named
 * here is public — the home, the room (a guest plays without an account), the
 * login, the appearance page, the scripts and the styles.
 *
 * A page served under two paths is named under both: "/" IS "/index.html"
 * for static serving, so the day the home needs a permission, both lines go in
 * (PagePermissionsTest holds the two together).
 */
internal object PagePermissions {
    val TABLE =
        mapOf(
            "/account.html" to Permission.ACCOUNT,
        )
}
