package app.kiko.salons

import app.kiko.data.SalonPin
import app.kiko.data.SalonRole
import app.kiko.data.SalonRoom
import app.kiko.data.SalonService
import app.kiko.data.uiText
import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.salon_connection_lost
import app.kiko.resources.salon_ended_by_host
import app.kiko.resources.salon_err_generic
import app.kiko.resources.salon_removed_you
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SalonPhase {
    Idle,
    Joining,
    Live,
    Reconnecting,

    /** Parti, ou salon terminé : l'écran du bilan s'affiche jusqu'à ce qu'on le ferme. */
    Ended,
}

/** Un emoji qui monte au-dessus de la scène, quelques secondes. */
data class FloatingReaction(val id: Long, val emoji: String)

data class SalonState(
    val phase: SalonPhase = SalonPhase.Idle,
    val salonId: String? = null,
    val room: SalonRoom? = null,
    /** Écran du salon ouvert ; sinon le mini-lecteur au-dessus des onglets. */
    val expanded: Boolean = true,
    val speaking: Set<String> = emptySet(),
    /** Les deux dernières phrases sous-titrées. */
    val captions: List<SalonCaption> = emptyList(),
    val captionsOn: Boolean = true,
    val micOn: Boolean = false,
    val reactions: List<FloatingReaction> = emptyList(),
    /** Les mots épinglés déjà mis au carnet pendant ce salon. */
    val savedPins: Set<Long> = emptySet(),
    /** Faux sans son sur cet appareil (iPhone pour l'instant, aperçu web). */
    val audio: Boolean = true,
    val notice: UiText? = null,
    /** Pourquoi le salon s'est arrêté pour nous (retiré, terminé, connexion perdue). */
    val endedReason: UiText? = null,
) {
    val active: Boolean
        get() = phase == SalonPhase.Joining || phase == SalonPhase.Live || phase == SalonPhase.Reconnecting
    val myRole: SalonRole get() = room?.myRole ?: SalonRole.Listener
    val isHost: Boolean get() = myRole == SalonRole.Host
}

/**
 * Le salon en cours : entrer, écouter, lever la main, monter sur scène, animer.
 * La salle est relue toutes les [PollEvery] ; le son, les voix actives et les sous-titres
 * arrivent par [SalonMedia].
 */
// Un geste du salon par fonction, comme SalonService ; toute erreur du serveur devient un message.
@Suppress("TooManyFunctions", "TooGenericExceptionCaught")
class SalonController(
    private val service: SalonService,
    private val scope: CoroutineScope,
    private val media: SalonMedia?,
    /** Un mot épinglé envoyé au carnet : le mot, la langue du salon, son titre. */
    private val onSaveWord: suspend (SalonPin, String, String) -> Unit = { _, _, _ -> },
) {
    private val current = MutableStateFlow(SalonState())
    val state: StateFlow<SalonState> = current

    private var poller: Job? = null
    private var noticeJob: Job? = null
    private var reactionSeq = 0L

    /** Entrer dans un salon en direct (ou rouvrir l'écran s'il est déjà en cours). */
    fun join(salonId: String) {
        val now = current.value
        if (now.active && now.salonId == salonId) return expand()
        if (now.active) leave()
        current.value = SalonState(SalonPhase.Joining, salonId, audio = media != null)
        scope.launch {
            try {
                service.join(salonId)
                current.update { it.copy(room = service.poll(salonId)) }
                connect(salonId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                current.value = SalonState(notice = e.uiText() ?: Res.string.salon_err_generic.ui())
                return@launch
            }
            if (current.value.salonId == salonId && current.value.phase == SalonPhase.Joining) {
                current.update { it.copy(phase = SalonPhase.Live) }
            }
            watch(salonId)
        }
    }

    fun expand() = current.update { it.copy(expanded = true) }

    fun minimize() = current.update { it.copy(expanded = false) }

    /** Partir : l'animateur qui part termine le salon. Le bilan s'affiche ensuite. */
    fun leave() {
        val id = current.value.salonId ?: return
        if (!current.value.active) return
        scope.launch { runCatching { service.leave(id) } }
        finish(null)
    }

    /** L'animateur termine le salon pour tout le monde. */
    fun endForAll() {
        val id = current.value.salonId ?: return
        scope.launch {
            runCatching {
                service.end(id)
                myId()?.let { service.sync(id, it) }
            }
        }
        finish(null)
    }

    /** Fermer le bilan. */
    fun close() {
        if (!current.value.active) current.value = SalonState()
    }

    fun toggleHand() = act { id ->
        val up = !(current.value.room?.handRaised ?: false)
        service.raiseHand(id, up)
    }

    fun answerInvite(accept: Boolean) = act { id ->
        val role = service.answerInvite(id, accept)
        if (role.onStage) myId()?.let { service.sync(id, it) }
    }

    /** Redescendre dans la salle. */
    fun stepDown() = act { id ->
        setMic(false)
        service.leaveStage(id)
        myId()?.let { service.sync(id, it) }
    }

    fun setMic(on: Boolean) {
        val now = current.value
        if (!now.myRole.onStage && on) return
        current.update { it.copy(micOn = on) }
        media?.setMicOn(on)
    }

    fun toggleCaptions() = current.update { it.copy(captionsOn = !it.captionsOn) }

    fun react(emoji: String) {
        media?.sendReaction(emoji)
        float(emoji)
    }

    fun savePin(pin: SalonPin) {
        val now = current.value
        if (pin.id in now.savedPins) return
        current.update { it.copy(savedPins = it.savedPins + pin.id) }
        val info = now.room?.info ?: return
        scope.launch { runCatching { onSaveWord(pin, info.language, info.title) } }
    }

    // L'animateur

    fun invite(userId: String) = act { id -> service.invite(id, userId) }

    fun moveToAudience(userId: String) = act { id ->
        service.leaveStage(id, userId)
        service.sync(id, userId)
    }

    fun remove(userId: String) = act { id ->
        service.remove(id, userId)
        service.sync(id, userId)
    }

    fun pin(term: String, meaning: String?) = act { id -> service.pin(id, term, meaning) }

    /** Une action sur le salon en cours, suivie d'une relecture de la salle ; l'erreur s'affiche un instant. */
    private fun act(block: suspend (String) -> Unit) {
        val id = current.value.salonId ?: return
        scope.launch {
            try {
                block(id)
                refresh(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice(e.uiText() ?: Res.string.salon_err_generic.ui())
            }
        }
    }

    private suspend fun connect(salonId: String) {
        val media = media ?: return
        val access = service.access(salonId)
        if (current.value.salonId != salonId) return
        media.connect(access.url, access.token, Listener(salonId))
    }

    private fun watch(salonId: String) {
        poller?.cancel()
        poller = scope.launch {
            while (current.value.salonId == salonId && current.value.active) {
                delay(PollEvery)
                runCatching { refresh(salonId) }
            }
        }
    }

    private suspend fun refresh(salonId: String) {
        val room = service.poll(salonId)
        if (current.value.salonId != salonId || !current.value.active) return
        val before = current.value.room
        current.update { it.copy(room = room) }
        when {
            room.removed -> finish(Res.string.salon_removed_you.ui())
            room.ended -> finish(Res.string.salon_ended_by_host.ui())
            before?.myRole?.onStage == true && !room.myRole.onStage -> setMic(false)
        }
    }

    private fun myId(): String? = current.value.room?.myId

    private fun finish(reason: UiText?) {
        poller?.cancel()
        media?.disconnect()
        current.update {
            it.copy(
                phase = SalonPhase.Ended,
                expanded = true,
                micOn = false,
                speaking = emptySet(),
                endedReason = reason,
            )
        }
    }

    private fun notice(text: UiText) {
        current.update { it.copy(notice = text) }
        noticeJob?.cancel()
        noticeJob = scope.launch {
            delay(NoticeFor)
            current.update { it.copy(notice = null) }
        }
    }

    private fun float(emoji: String) {
        val reaction = FloatingReaction(++reactionSeq, emoji)
        current.update { it.copy(reactions = (it.reactions + reaction).takeLast(MaxReactions)) }
        scope.launch {
            delay(ReactionFor)
            current.update { s -> s.copy(reactions = s.reactions.filterNot { it.id == reaction.id }) }
        }
    }

    private inner class Listener(private val salonId: String) : SalonMediaListener {
        private fun mine() = current.value.salonId == salonId && current.value.active

        override fun onConnected() {
            if (mine() && current.value.micOn) media?.setMicOn(true)
        }

        override fun onSpeaking(ids: Set<String>) {
            if (mine()) current.update { it.copy(speaking = ids) }
        }

        override fun onCaption(caption: SalonCaption) {
            if (!mine()) return
            current.update { s ->
                val kept = s.captions.filterNot { it.segment == caption.segment }
                s.copy(captions = (kept + caption).takeLast(MaxCaptions))
            }
        }

        override fun onReaction(emoji: String) {
            if (mine()) float(emoji)
        }

        override fun onReconnecting() {
            if (mine()) current.update { it.copy(phase = SalonPhase.Reconnecting) }
        }

        override fun onReconnected() {
            if (mine()) current.update { it.copy(phase = SalonPhase.Live) }
        }

        override fun onFailed(message: String) {
            if (mine()) finish(Res.string.salon_connection_lost.ui())
        }
    }

    companion object {
        val PollEvery = 2500.milliseconds
        val NoticeFor = 3.seconds
        val ReactionFor = 3.seconds
        const val MaxReactions = 8
        const val MaxCaptions = 2
    }
}
