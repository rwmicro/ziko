package app.kiko.auth

import app.kiko.data.AccountException
import app.kiko.data.AccountService
import app.kiko.resources.Res
import app.kiko.resources.delete_apple_cancelled

/**
 * Suppression du compte, avec révocation de l'autorisation Apple s'il y en a une.
 * Fermer la fenêtre d'Apple arrête tout, une fois : au deuxième essai on supprime sans elle, pour que
 * quelqu'un qui n'a plus accès à son compte Apple puisse quand même partir.
 */
class AccountDeletion(
    private val usesApple: () -> Boolean,
    private val askApple: suspend () -> AppleRevocation,
    private val deleteAccount: suspend (exitReason: String?, appleCode: String?) -> Unit,
) {
    constructor(account: AccountService, social: SocialSignIn) :
        this(account::usesApple, social::appleRevocation, account::deleteAccount)

    private var skipApple = false

    suspend fun delete(exitReason: String?) {
        val revocation = if (usesApple() && !skipApple) askApple() else AppleRevocation.Unavailable
        if (revocation == AppleRevocation.Cancelled) {
            skipApple = true
            throw AccountException(Res.string.delete_apple_cancelled)
        }
        deleteAccount(exitReason, (revocation as? AppleRevocation.Code)?.value)
    }
}
