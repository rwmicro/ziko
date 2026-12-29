package app.kiko.calls

import androidx.compose.runtime.Immutable

/**
 * L'image d'un appel, en plus du son. Le même objet que [CallMedia] l'implémente quand il sait filmer.
 * Un appel commence toujours en audio : rien ne filme avant [setCamera], et l'image de l'autre n'est
 * même pas téléchargée avant [showPartner].
 */
interface CallVideo {
    fun setCamera(on: Boolean)
    /** Avant ou arrière. */
    fun switchCamera()
    fun showPartner(show: Boolean)
    /** Passe sur le haut-parleur si le son sort par l'écouteur. Un casque garde le son. Vrai si ça a changé. */
    fun speakerForVideo(): Boolean
}

@Immutable
data class VideoState(
    /** Le serveur l'autorise (interrupteur « video ») et le téléphone sait le faire. */
    val available: Boolean = false,
    val camera: Boolean = false,
    /** Ma caméra n'a pas pu s'allumer. */
    val failed: Boolean = false,
    val partnerCamera: Boolean = false,
    /** J'ai touché « Voir » pendant cet appel. */
    val accepted: Boolean = false,
) {
    val showsPartner: Boolean get() = partnerCamera && accepted
    val asksToShow: Boolean get() = partnerCamera && !accepted
    /** L'écran passe en vidéo dès qu'il y a une image à montrer, la mienne ou la sienne. */
    val onScreen: Boolean get() = camera || showsPartner
}
