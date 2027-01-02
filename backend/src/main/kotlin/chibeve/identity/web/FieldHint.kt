package chibeve.identity.web

import chibeve.identity.domain.model.PasswordPolicy
import chibeve.identity.domain.model.Username
import chibeve.identity.web.dto.FieldHintView

/**
 * Which field of an already refused request (400) to point at, and what it
 * needs. It formats only what was refused: it never reflects what was
 * submitted, nor whether an account exists.
 */
internal object FieldHint {
    fun of(
        action: String,
        fields: Map<String, String>,
    ): FieldHintView {
        val username = fields["username"].orEmpty()
        val password = fields["password"].orEmpty()
        val passwordHelp = "Scegli una password da 15 a 128 caratteri."
        return when {
            action == "register" && Username.register(username) == null ->
                FieldHintView(
                    "username",
                    "Usa 3–24 caratteri. Inizia con una lettera o un numero, poi puoi usare anche punto, trattino e trattino basso.",
                )
            action == "register" -> FieldHintView("password", passwordHelp)
            action == "login" && Username.login(username) == null -> FieldHintView("username", "Controlla il nome utente inserito.")
            action == "change-password" && PasswordPolicy.validAttempt(password) -> FieldHintView("newPassword", passwordHelp)
            else -> FieldHintView("password", "Inserisci la tua password attuale, fino a 128 caratteri.")
        }
    }
}
