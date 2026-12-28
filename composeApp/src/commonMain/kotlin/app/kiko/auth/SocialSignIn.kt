package app.kiko.auth

import androidx.compose.runtime.Composable
import app.kiko.data.AccountService
import app.kiko.data.SignedInUser
import app.kiko.data.SocialProvider

/**
 * Connexion avec Apple ou Google, par la fenêtre native quand la plateforme en a une :
 * - iPhone : Apple natif (Face ID), Google dans une fenêtre de connexion intégrée ;
 * - Android : Google natif (Gestionnaire d'identifiants), Apple dans un onglet du navigateur ;
 * - aperçu web : les deux par redirection.
 *
 * On ne demande au fournisseur que l'e-mail : ni nom, ni photo. Le prénom et la date de naissance
 * sont demandés dans l'app, à l'étape « Faisons connaissance ».
 */
interface SocialSignIn {
    /**
     * Le compte connecté ; null si la personne a fermé la fenêtre, ou si la connexion continue
     * dans le navigateur (elle revient alors par ziko://login, voir AccountService.signedInFromBrowser).
     * Lève AccountException avec un message à montrer tel quel.
     */
    suspend fun signIn(provider: SocialProvider): SignedInUser?

    /**
     * Avant de supprimer un compte créé avec Apple : rouvre la fenêtre d'Apple et rend le code qui permet au
     * serveur de révoquer l'autorisation (règle 5.1.1(v) de l'App Store).
     */
    suspend fun appleRevocation(): AppleRevocation = AppleRevocation.Unavailable
}

sealed interface AppleRevocation {
    /** Code à usage unique, valable 5 minutes. */
    data class Code(val value: String) : AppleRevocation
    data object Cancelled : AppleRevocation

    /** Pas de fenêtre native (Android, web), ou Apple a répondu par une erreur : on supprime sans révoquer. */
    data object Unavailable : AppleRevocation
}

@Composable
expect fun rememberSocialSignIn(account: AccountService): SocialSignIn
