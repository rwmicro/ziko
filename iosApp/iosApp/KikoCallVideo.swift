import AVFoundation
import ComposeApp
import LiveKit
import UIKit

/// L'image de l'appel sur iPhone. KikoCallMedia ouvre la salle et la passe ici ; tout se fait sur le fil
/// principal (Kotlin ouvre et ferme la salle depuis un autre). L'image de l'autre n'est demandée au serveur qu'après « Voir » (showPartner).
@MainActor
final class KikoCallVideo {
    /// 540p suffit pour un visage sur un téléphone ; à deux, une seule qualité.
    nonisolated static let roomOptions = RoomOptions(
        defaultCameraCaptureOptions: CameraCaptureOptions(position: .front, dimensions: .h540_169),
        defaultVideoPublishOptions: VideoPublishOptions(simulcast: false)
    )

    private final class Slot {
        let view: VideoView
        let mine: Bool
        init(view: VideoView, mine: Bool) {
            self.view = view
            self.mine = mine
        }
    }

    private var room: Room?
    private var listener: CallMediaListener?
    private var accepted = false
    private var cameraWanted = false
    private var cameraTask: Task<Void, Never>?
    private var slots: [Slot] = []

    nonisolated init() {}

    func open(room: Room, listener: CallMediaListener) {
        self.room = room
        self.listener = listener
        accepted = false
        cameraWanted = false
    }

    func close() {
        room = nil
        listener = nil
        accepted = false
        cameraWanted = false
        slots.forEach { $0.view.track = nil }
        slots.removeAll()
        UIApplication.shared.isIdleTimerDisabled = false
    }

    /// Une nouvelle de la salle : on se remet d'accord avec elle, si c'est toujours la nôtre.
    nonisolated func changed(in room: Room) {
        DispatchQueue.main.async {
            guard self.room === room else { return }
            self.refresh()
        }
    }

    /// Qui filme, ce qu'on reçoit, quelle vue montre quoi.
    func refresh() {
        guard let room else { return }
        let partner = partnerCamera(room)
        // Sans effet si le serveur le sait déjà.
        if let partner { Task { try? await partner.set(subscribed: self.accepted) } }
        listener?.onPartnerCamera(on: partner.map { !$0.isMuted } ?? false)
        slots.forEach(show)
    }

    private func partnerCamera(_ room: Room) -> RemoteTrackPublication? {
        room.remoteParticipants.values.lazy
            .compactMap { $0.firstCameraPublication as? RemoteTrackPublication }
            .first
    }

    private func show(_ slot: Slot) {
        guard let room else { return }
        let track: VideoTrack?
        if slot.mine {
            track = room.localParticipant.firstCameraVideoTrack
        } else {
            track = accepted ? partnerCamera(room)?.track as? VideoTrack : nil
        }
        slot.view.track = track
    }

    func setCamera(on: Bool) {
        cameraWanted = on
        guard let room else { return }
        let previous = cameraTask
        // Allumer et couper très vite : dans l'ordre, et seul le dernier choix compte.
        cameraTask = Task { [weak self] in
            await previous?.value
            guard let self, self.room === room, self.cameraWanted == on else { return }
            do {
                try await room.localParticipant.setCamera(enabled: on)
            } catch {
                if on, self.room === room {
                    self.cameraWanted = false
                    self.listener?.onCameraFailed()
                }
            }
            self.refresh()
        }
    }

    func switchCamera() {
        guard let track = room?.localParticipant.firstCameraVideoTrack as? LocalVideoTrack,
              let capturer = track.capturer as? CameraCapturer else { return }
        Task { _ = try? await capturer.switchCameraPosition() }
    }

    func showPartner(show: Bool) {
        accepted = show
        refresh()
    }

    /// Le haut-parleur, sauf si un casque ou la voiture a déjà le son.
    nonisolated func speakerForVideo() -> Bool {
        let session = AVAudioSession.sharedInstance()
        guard session.currentRoute.outputs.contains(where: { $0.portType == .builtInReceiver }) else { return false }
        return (try? session.overrideOutputAudioPort(.speaker)) != nil
    }

    func createVideoView(mine: Bool) -> UIView {
        let view = VideoView()
        view.layoutMode = .fill
        // Mon image est en miroir avec la caméra avant seulement (réglage « auto » de LiveKit).
        view.mirrorMode = mine ? .auto : .off
        view.isUserInteractionEnabled = false
        let slot = Slot(view: view, mine: mine)
        slots.append(slot)
        show(slot)
        // Une image à l'écran : le téléphone ne doit pas s'éteindre.
        UIApplication.shared.isIdleTimerDisabled = true
        return view
    }

    func releaseVideoView(view: UIView) {
        slots.filter { $0.view === view }.forEach { $0.view.track = nil }
        slots.removeAll { $0.view === view }
        if slots.isEmpty { UIApplication.shared.isIdleTimerDisabled = false }
    }
}

// MARK: - KikoCallMedia : la partie image

extension KikoCallMedia {
    func setCamera(on: Bool) {
        DispatchQueue.main.async { self.video.setCamera(on: on) }
    }

    func switchCamera() {
        DispatchQueue.main.async { self.video.switchCamera() }
    }

    func showPartner(show: Bool) {
        DispatchQueue.main.async { self.video.showPartner(show: show) }
    }

    func speakerForVideo() -> Bool { video.speakerForVideo() }

    // Compose crée et retire ses vues sur le fil principal.
    func createVideoView(mine: Bool) -> UIView {
        MainActor.assumeIsolated { video.createVideoView(mine: mine) }
    }

    func releaseVideoView(view: UIView) {
        MainActor.assumeIsolated { video.releaseVideoView(view: view) }
    }

    func room(_ room: Room, participant: RemoteParticipant, didPublishTrack publication: RemoteTrackPublication) {
        video.changed(in: room)
    }

    func room(_ room: Room, participant: RemoteParticipant, didUnpublishTrack publication: RemoteTrackPublication) {
        video.changed(in: room)
    }

    func room(_ room: Room, participant: RemoteParticipant, didSubscribeTrack publication: RemoteTrackPublication) {
        video.changed(in: room)
    }

    func room(_ room: Room, participant: RemoteParticipant, didUnsubscribeTrack publication: RemoteTrackPublication) {
        video.changed(in: room)
    }

    func room(_ room: Room, participant: Participant, trackPublication: TrackPublication, didUpdateIsMuted isMuted: Bool) {
        video.changed(in: room)
    }
}
