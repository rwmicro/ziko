package app.kiko.android

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.kiko.App
import app.kiko.auth.handleAuthCallback
import app.kiko.calls.Calls
import app.kiko.notifications.AppVisibility
import app.kiko.notifications.DeepLinks

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Avant Android 12, Lézo est dans le fond de la fenêtre (themes.xml) : il ne doit pas rester derrière l'app.
        window.setBackgroundDrawableResource(R.color.launch_background)
        // Android 12+ efface son écran de lancement en fondu : Lézo clignoterait. L'app affiche déjà le même dessous.
        if (Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { it.remove() }
        handleAuthCallback(intent)
        if (savedInstanceState == null) handle(intent)
        setContent { App() }
    }

    // singleTop : le retour du navigateur arrive ici quand l'app est au premier plan, l'écran en cours est gardé.
    // (Pas de singleTask, qui exposerait au détournement de tâche « StrandHogg ».)
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthCallback(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        AppVisibility.foreground = true
        // Par-dessus l'écran verrouillé seulement le temps d'un appel.
        if (!Calls.controller.state.value.busy) showOverLockScreen(false)
    }

    override fun onPause() {
        AppVisibility.foreground = false
        super.onPause()
    }

    /** Une notification, un lien ou un widget touché : la discussion à ouvrir, ou l'appel qui sonne. */
    private fun handle(intent: Intent?) {
        when (intent?.action) {
            ActionAnswerCall, ActionShowCall -> {
                val call = intent.getStringExtra(ExtraCall) ?: return
                showOverLockScreen(true)
                if (intent.action == ActionAnswerCall) Calls.answer(call)
                return
            }
        }
        val uri = intent?.data
        val chatLink = uri?.scheme == "ziko" && uri.host == "chat"
        val fromUri = if (chatLink) uri?.lastPathSegment?.takeUnless { it == "home" } else null

        val conversation = intent?.getStringExtra(ExtraConversation) ?: fromUri
        val tapped = intent?.getStringExtra(ExtraType)
        if (conversation != null || tapped != null || chatLink) {
            val type = tapped ?: if (fromUri != null) "uri" else null
            DeepLinks.open(conversation, intent?.getStringExtra(ExtraOutbox), type)
        }
    }

    private fun showOverLockScreen(on: Boolean) {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(on)
            setTurnScreenOn(on)
        }
    }

    companion object {
        const val ActionAnswerCall = "app.kiko.call.ANSWER"
        const val ActionShowCall = "app.kiko.call.SHOW"
        const val ExtraCall = "app.kiko.call_id"
        const val ExtraConversation = "app.kiko.conversation_id"
        const val ExtraOutbox = "app.kiko.outbox_id"
        const val ExtraType = "app.kiko.type"
    }
}
