package chibeve.identity.infrastructure

import chibeve.identity.application.AccountChange
import chibeve.identity.application.Attempts
import chibeve.identity.application.ChangePassword
import chibeve.identity.application.CheckPermission
import chibeve.identity.application.DeleteAccount
import chibeve.identity.application.LogIn
import chibeve.identity.application.LogOut
import chibeve.identity.application.OpenSession
import chibeve.identity.application.Register
import chibeve.identity.application.SweepSessions
import chibeve.identity.infrastructure.persistence.PostgresIdentityUnitOfWork
import chibeve.identity.infrastructure.security.CryptoSessionTokens
import chibeve.identity.infrastructure.security.ScryptPasswordHasher
import chibeve.platform.db.Database

/** The composition root of identity: its use cases, wired to Postgres, scrypt and the platform's tokens. */
internal class IdentityModule(
    val openSession: OpenSession,
    val register: Register,
    val logIn: LogIn,
    val logOut: LogOut,
    val changePassword: ChangePassword,
    val deleteAccount: DeleteAccount,
    val checkPermission: CheckPermission,
    val sweep: SweepSessions,
) {
    companion object {
        fun on(database: Database): IdentityModule {
            val unit = PostgresIdentityUnitOfWork(database)
            val hasher = ScryptPasswordHasher()
            val attempts = Attempts(unit, CryptoSessionTokens)
            val change = AccountChange(attempts, hasher)
            return IdentityModule(
                OpenSession(attempts),
                Register(attempts, hasher),
                LogIn(attempts, hasher),
                LogOut(attempts),
                ChangePassword(attempts, change, hasher),
                DeleteAccount(attempts, change),
                CheckPermission(unit, CryptoSessionTokens),
                SweepSessions(unit),
            )
        }
    }
}
