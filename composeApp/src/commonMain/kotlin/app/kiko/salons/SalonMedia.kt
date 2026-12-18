package app.kiko.salons

/**
 * Le son d'un salon : LiveKit sur Android (androidApp/.../salons/LiveKitSalonMedia.kt) et sur iPhone
 * (iosApp/iosApp/KikoSalons.swift). Sans lui (aperçu web), on voit la salle, la scène et les mots
 * épinglés, mais on n'entend rien. Un seul salon à la fois.
 */
interface SalonMedia {
    /** Entre dans la salle, micro coupé. Les nouvelles arrivent par [listener]. */
    fun connect(url: String, token: String, listener: SalonMediaListener)

    /** Sur scène seulement (le jeton ou les droits LiveKit refusent le micro aux autres). */
    fun setMicOn(on: Boolean)

    /** Un applaudissement, un rire : envoyé à toute la salle, sans garantie d'arrivée. */
    fun sendReaction(emoji: String)

    fun disconnect()
}

interface SalonMediaListener {
    fun onConnected()

    /** Les identifiants des comptes qui parlent en ce moment (anneau vert). */
    fun onSpeaking(ids: Set<String>)

    fun onCaption(caption: SalonCaption)

    fun onReaction(emoji: String)

    fun onReconnecting()

    fun onReconnected()

    /** Connexion perdue ou refusée. */
    fun onFailed(message: String)
}

/**
 * Une phrase sous-titrée. Les envois intermédiaires d'une même phrase ([segment]) la remplacent,
 * jusqu'à [final].
 */
data class SalonCaption(
    val segment: String,
    val speakerId: String,
    val text: String,
    val final: Boolean,
)

/** Le son des salons de l'app, posé par le code natif au démarrage. */
object Salons {
    var media: SalonMedia? = null
        private set

    fun install(media: SalonMedia?) {
        this.media = media
    }

    /** Les réactions proposées sous la scène. */
    val Reactions = listOf("👏", "😂", "❤️")
}
