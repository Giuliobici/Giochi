package chibeve.identity.web.guard

import chibeve.identity.domain.model.Permission
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PagePermissionsTest {
    @Test
    fun theFrontDoorIsGuardedLikeTheHome() {
        // static serving answers "/" with /index.html: the two must never differ
        assertEquals(PagePermissions.TABLE["/index.html"], PagePermissions.TABLE["/"])
    }

    @Test
    fun theAccountPageNeedsAnAccountAndTheRoomDoesNot() {
        assertEquals(Permission.ACCOUNT, PagePermissions.TABLE["/account.html"])
        for (page in listOf("/stanza.html", "/login.html", "/aspetto.html")) assertEquals(null, PagePermissions.TABLE[page], page)
    }
}
