package app.kiko

import androidx.compose.runtime.saveable.Saver
import app.kiko.onboarding.OnboardingState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Écran affiché par l'app. */
@Serializable
internal sealed interface Screen {
    @Serializable
    data object Loading : Screen

    @Serializable
    data object Welcome : Screen

    @Serializable
    data object SignIn : Screen

    /** « Mot de passe oublié ? » ; [email] : l'adresse déjà saisie à la connexion. */
    @Serializable
    data class ResetPassword(val email: String) : Screen

    @Serializable
    data object Catalog : Screen

    /** L'app avec des partenaires d'exemple, sans compte ni serveur. */
    @Serializable
    data object Demo : Screen

    @Serializable
    data class Onboarding(val state: OnboardingState) : Screen

    @Serializable
    data class Home(val firstName: String) : Screen

    companion object {
        /**
         * Garde l'écran à la mort du processus. Le mot de passe et le code n'y entrent jamais (voir
         * [OnboardingState]). L'accueil repasse par Loading : la session doit d'abord être relue.
         */
        val Saver: Saver<Screen, String> =
            Saver(
                save = { screen ->
                    val kept = when (screen) {
                        is Home -> Loading
                        is ResetPassword -> SignIn
                        else -> screen
                    }
                    Json.encodeToString(serializer(), kept)
                },
                restore = { saved -> runCatching { Json.decodeFromString(serializer(), saved) }.getOrNull() },
            )
    }
}
