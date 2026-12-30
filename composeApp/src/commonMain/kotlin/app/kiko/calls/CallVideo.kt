package app.kiko.calls

import androidx.compose.runtime.Immutable

/**
 * L'image d'un appel, en plus du son. Le même objet que [CallMedia] l'implémente quand il sait filmer.
 * Rien ne filme avant que l'appel soit décroché et que [setCamera] soit demandé, et l'image de l'autre n'est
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
    /** Appel lancé avec le bouton caméra : la mienne s'allume quand l'autre décroche. */
    val wanted: Boolean = false,
    /** Je voulais la vidéo, mais elle est coupée côté serveur ou absente ici : l'appel reste en audio. */
    val refused: Boolean = false,
    /** Ma caméra n'a pas pu s'allumer. */
    val failed: Boolean = false,
    val partnerCamera: Boolean = false,
    /** J'ai touché « Voir » pendant cet appel. */
    val accepted: Boolean = false,
) {
    /** Je voulais ma caméra et je ne l'ai pas : l'écran dit pourquoi. */
    val missing: Boolean get() = failed || refused
    val showsPartner: Boolean get() = partnerCamera && accepted
    val asksToShow: Boolean get() = partnerCamera && !accepted
    /** L'écran passe en vidéo dès qu'il y a une image à montrer, la mienne ou la sienne. */
    val onScreen: Boolean get() = camera || showsPartner
}
