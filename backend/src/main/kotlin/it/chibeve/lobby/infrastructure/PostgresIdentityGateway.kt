package it.chibeve.lobby.infrastructure

import it.chibeve.lobby.application.AccountIdentity
import it.chibeve.lobby.application.Actor
import it.chibeve.lobby.application.IdentityGateway
import it.chibeve.lobby.application.tokenHash
import it.chibeve.persistence.one
import java.sql.Connection
import java.util.UUID

// Adapter to the existing Account context. Lobby itself never sees account/session tables.
internal class PostgresIdentityGateway(
    private val c: Connection,
) : IdentityGateway {
    override fun actor(
        lobbyId: UUID,
        accountCookie: String,
        guestCookie: String,
    ): Actor? {
        if (accountCookie.isNotBlank()) {
            val member =
                c.one(
                    """SELECT p.id, s.csrf FROM lobby_players p JOIN sessions s ON s.account_id=p.account_id
                WHERE p.lobby_id=? AND s.token_hash=? AND s.expires_at>now()""",
                    lobbyId,
                    tokenHash(accountCookie),
                ) { Actor(it.getObject(1, UUID::class.java), it.getString(2)) }
            if (member != null) return member
        }
        if (guestCookie.isBlank()) return null
        return c.one(
            "SELECT id, csrf_token FROM lobby_players WHERE lobby_id=? AND guest_token_hash=?",
            lobbyId,
            tokenHash(guestCookie),
        ) { Actor(it.getObject(1, UUID::class.java), it.getString(2)) }
    }

    override fun account(
        cookie: String,
        lock: Boolean,
    ): AccountIdentity? {
        if (cookie.isBlank()) return null
        val sql =
            "SELECT account_id, csrf FROM sessions WHERE token_hash=? AND account_id IS NOT NULL AND expires_at>now()" +
                if (lock) " FOR UPDATE" else ""
        return c.one(sql, tokenHash(cookie)) { AccountIdentity(it.getObject(1, UUID::class.java), it.getString(2)) }
    }
}
