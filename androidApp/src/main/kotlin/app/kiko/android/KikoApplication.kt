package app.kiko.android

import android.app.Application
import app.kiko.android.calls.AndroidCallSystem
import app.kiko.android.calls.CallNotifications
import app.kiko.android.calls.LiveKitMedia
import app.kiko.android.calls.MlKitVoiceTranscriber
import app.kiko.android.push.KikoNotifier
import app.kiko.android.salons.LiveKitSalonMedia
import app.kiko.android.store.PlayStore
import app.kiko.calls.Calls
import app.kiko.android.widgets.KikoWidgets
import app.kiko.device.installCrashHandler
import app.kiko.media.VoiceTranscription
import app.kiko.notifications.KikoAndroid
import app.kiko.notifications.PushRegistry
import app.kiko.plus.Store
import app.kiko.salons.Salons
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class KikoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        KikoAndroid.context = this
        installCrashHandler(this)
        KikoAndroid.onWidgetsChanged = KikoWidgets::refreshAll
        KikoNotifier.createChannels(this)
        CallNotifications.createChannels(this)
        // Appels audio : LiveKit pour le son, notification d'appel et Telecom pour le téléphone.
        Calls.install(LiveKitMedia(this), AndroidCallSystem(this))
        // Salons : la même LiveKit, une salle à plusieurs, sous-titres compris.
        Salons.install(LiveKitSalonMedia(this))
        // « Transcrire » sous un vocal reçu : sur le téléphone, jamais ailleurs.
        VoiceTranscription.transcriber = MlKitVoiceTranscriber(this, CoroutineScope(SupervisorJob() + Dispatchers.Main))
        // Ziko Plus : Google Play Billing ; le serveur vérifie chaque achat auprès de Google.
        Store.bridge = PlayStore(this)
        startFirebase()
    }

    /**
     * Firebase est lancé à la main, avec les identifiants de firebase.properties (pas de plugin
     * google-services) : sans eux, l'app tourne normalement, sans notifications.
     */
    private fun startFirebase() {
        if (BuildConfig.FIREBASE_APP_ID.isBlank() || BuildConfig.FIREBASE_PROJECT_ID.isBlank()) return
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(
                    this,
                    FirebaseOptions.Builder()
                        .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                        .setApiKey(BuildConfig.FIREBASE_API_KEY)
                        .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                        .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                        .build(),
                )
            }
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                PushRegistry.onToken(token, "android", "alert", null, false)
            }
        }
        // Firebase mal configuré : l'app continue sans notifications.
    }
}
