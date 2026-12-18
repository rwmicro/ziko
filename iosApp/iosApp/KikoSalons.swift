import AVFoundation
import Foundation
import ComposeApp
import LiveKit

/// Le son d'un salon audio sur iPhone, avec le SDK LiveKit : une salle à plusieurs, micro coupé en
/// entrant, haut-parleur par défaut (ou casque/Bluetooth s'il est branché).
/// Les sous-titres arrivent en flux texte sur « lk.transcription » (agent livekit/salon-captions),
/// les réactions en messages de données sur « kiko.reaction ».
final class KikoSalons: NSObject, SalonMedia, RoomDelegate, @unchecked Sendable {
    static let shared = KikoSalons()

    private var room: Room?
    private var listener: SalonMediaListener?

    func start() {
        Salons.shared.install(media: self)
    }

    func connect(url: String, token: String, listener_ listener: SalonMediaListener) {
        disconnect()
        let room = Room(delegate: self)
        self.room = room
        self.listener = listener
        Task {
            do {
                configureSalonAudioSession()
                try? AudioManager.shared.setEngineAvailability(.default)
                try await room.registerTextStreamHandler(for: Self.captionsTopic) { [weak self, weak room] reader, _ in
                    guard let self, let room else { return }
                    let attributes = reader.info.attributes
                    let segment = attributes["lk.segment_id"] ?? reader.info.id
                    let speaker = attributes["kiko.speaker"] ?? ""
                    let final = attributes["lk.transcription_final"] == "true"
                    Task {
                        if let text = try? await reader.readAll(),
                           !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                            let caption = SalonCaption(segment: segment, speakerId: speaker, text: text, final: final)
                            self.tell(room) { $0.onCaption(caption: caption) }
                        }
                    }
                }
                try await room.connect(url: url, token: token)
                tell(room) { $0.onConnected() }
            } catch {
                tell(room) { $0.onFailed(message: error.localizedDescription) }
            }
        }
    }

    func setMicOn(on: Bool) {
        guard let room else { return }
        Task { _ = try? await room.localParticipant.setMicrophone(enabled: on) }
    }

    func sendReaction(emoji: String) {
        guard let room else { return }
        let payload = Data(String(emoji.prefix(Self.maxReaction)).utf8)
        let options = DataPublishOptions(topic: Self.reactionTopic, reliable: false)
        Task { try? await room.localParticipant.publish(data: payload, options: options) }
    }

    func disconnect() {
        let old = room
        room = nil
        listener = nil
        guard let old else { return }
        Task {
            await old.unregisterTextStreamHandler(for: Self.captionsTopic)
            await old.disconnect()
            // Si aucun appel CallKit n'est en cours, on rend la main au mode passif de KikoCalls.
            if !KikoCalls.shared.hasActiveCall {
                try? AudioManager.shared.setEngineAvailability(.none)
            }
        }
    }

    private func configureSalonAudioSession() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(
            .playAndRecord,
            mode: .voiceChat,
            options: [.defaultToSpeaker, .allowBluetooth, .allowBluetoothA2DP]
        )
        try? session.setActive(true)
    }

    private func tell(_ room: Room, _ block: @escaping (SalonMediaListener) -> Void) {
        DispatchQueue.main.async { [weak self] in
            guard let self, self.room === room, let listener = self.listener else { return }
            block(listener)
        }
    }

    func room(_ room: Room, didUpdateSpeakingParticipants participants: [Participant]) {
        let ids = Set(participants.compactMap { $0.identity?.stringValue })
        tell(room) { $0.onSpeaking(ids: ids) }
    }

    func room(_ room: Room, participant: RemoteParticipant?, didReceiveData data: Data,
              forTopic topic: String, encryptionType: EncryptionType) {
        guard topic == Self.reactionTopic,
              let emoji = String(data: data, encoding: .utf8),
              !emoji.isEmpty else { return }
        let trimmed = String(emoji.prefix(Self.maxReaction))
        tell(room) { $0.onReaction(emoji: trimmed) }
    }

    func room(_ room: Room, didUpdateConnectionState connectionState: ConnectionState, from oldConnectionState: ConnectionState) {
        if connectionState == .reconnecting {
            tell(room) { $0.onReconnecting() }
        } else if connectionState == .connected && oldConnectionState == .reconnecting {
            tell(room) { $0.onReconnected() }
        }
    }

    func room(_ room: Room, didDisconnectWithError error: LiveKitError?) {
        guard let error else { return }
        tell(room) { $0.onFailed(message: error.localizedDescription) }
    }

    private static let captionsTopic = "lk.transcription"
    private static let reactionTopic = "kiko.reaction"
    private static let maxReaction = 8
}
