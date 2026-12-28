import AVFoundation
import Foundation
import Speech
import ComposeApp
import LiveKit

/// Les sous-titres d'appel transcrits sur l'iPhone, avec la reconnaissance vocale d'Apple.
///
/// `requiresOnDeviceRecognition` est toujours vrai : le son n'est jamais envoyé à Apple. Si l'iPhone
/// n'a pas le modèle de la langue, `prepare` répond « unavailable » et l'app passe par Speechmatics.
///
/// Apple prévoit des phrases, pas une conversation : une tâche s'arrête au bout d'une minute environ,
/// et ne rend son résultat définitif qu'une fois finie. On en ouvre donc une par phrase : après un
/// court silence, la tâche est close et la suivante prend le relais, sans perdre de son entre les deux.
final class KikoTranscriber: NSObject, DeviceTranscriber, AudioRenderer, @unchecked Sendable {
    /// Une phrase en cours de reconnaissance.
    private final class Phrase {
        let request = SFSpeechAudioBufferRecognitionRequest()
        var task: SFSpeechRecognitionTask?
        /// Le son reçu avant que la tâche démarre (la précédente finit encore).
        var backlog: [AVAudioPCMBuffer] = []
        var text = ""
        var changedAt = Date()
        let openedAt = Date()
        var closedAt: Date?
    }

    /// Tout l'état se lit et se change sur cette file.
    private let queue = DispatchQueue(label: "app.ziko.speech")
    private var recognizer: SFSpeechRecognizer?
    private var listener: DeviceTranscriptListener?
    private var vocabulary: [String] = []
    private var current: Phrase?
    private var closing: Phrase?
    private var timer: DispatchSourceTimer?
    private var failures = 0

    // MARK: - DeviceTranscriber (appelé par Kotlin)

    func prepare(language: String, onResult: @escaping (DeviceSpeechStatus) -> Void) {
        let answer: (DeviceSpeechStatus) -> Void = { status in
            DispatchQueue.main.async { onResult(status) }
        }
        // D'abord ce que sait faire l'iPhone : inutile de demander la permission pour rien.
        guard let recognizer = Self.recognizer(for: language), recognizer.supportsOnDeviceRecognition else {
            answer(.unavailable)
            return
        }
        SFSpeechRecognizer.requestAuthorization { status in
            switch status {
            case .authorized: answer(recognizer.isAvailable ? .ready : .unavailable)
            default: answer(.refused)
            }
        }
    }

    func start(language: String, vocabulary: [String], listener: DeviceTranscriptListener) {
        queue.async {
            self.reset()
            guard let recognizer = Self.recognizer(for: language) else {
                listener.onFailed(message: "langue inconnue")
                return
            }
            let callbacks = OperationQueue()
            callbacks.underlyingQueue = self.queue
            recognizer.queue = callbacks
            self.recognizer = recognizer
            self.listener = listener
            self.vocabulary = Array(vocabulary.prefix(Self.maxVocabulary))
            self.open()

            let timer = DispatchSource.makeTimerSource(queue: self.queue)
            timer.schedule(deadline: .now() + Self.tick, repeating: Self.tick)
            timer.setEventHandler { [weak self] in self?.watch() }
            timer.resume()
            self.timer = timer
            AudioManager.shared.add(localAudioRenderer: self)
        }
    }

    func stop() {
        queue.async { self.reset() }
    }

    // MARK: - Le micro (LiveKit)

    func render(pcmBuffer: AVAudioPCMBuffer) {
        // Le tampon de WebRTC est réutilisé dès le retour : on le copie ici.
        guard let copy = pcmBuffer.monoFloat() else { return }
        queue.async {
            guard let phrase = self.current else { return }
            if phrase.task == nil {
                phrase.backlog.append(copy)
            } else {
                phrase.request.append(copy)
            }
        }
    }

    // MARK: - Une tâche par phrase (sur `queue`)

    private func open() {
        let phrase = Phrase()
        phrase.request.requiresOnDeviceRecognition = true
        phrase.request.shouldReportPartialResults = true
        phrase.request.taskHint = .dictation
        phrase.request.contextualStrings = vocabulary
        if #available(iOS 16.0, *) { phrase.request.addsPunctuation = true }
        current = phrase
        if closing == nil { begin(phrase) }
    }

    private func begin(_ phrase: Phrase) {
        phrase.task = recognizer?.recognitionTask(with: phrase.request) { [weak self, weak phrase] result, error in
            // Déjà sur `queue` (voir recognizer.queue).
            guard let self, let phrase, phrase === self.current || phrase === self.closing else { return }
            if let result {
                let text = result.bestTranscription.formattedString
                if result.isFinal {
                    self.done(phrase, text: text.isEmpty ? phrase.text : text, error: nil)
                    return
                }
                if !text.isEmpty, text != phrase.text {
                    phrase.text = text
                    phrase.changedAt = Date()
                    if phrase === self.current { self.listener?.onPartial(text: text) }
                }
            }
            if let error { self.done(phrase, text: phrase.text, error: error) }
        }
        guard phrase.task != nil else {
            fail("tâche refusée")
            return
        }
        phrase.backlog.forEach(phrase.request.append)
        phrase.backlog.removeAll()
    }

    /// Clôt la phrase en cours : son texte définitif arrive ensuite, la suite va déjà dans la prochaine.
    private func cut(_ phrase: Phrase) {
        phrase.closedAt = Date()
        phrase.request.endAudio()
        closing = phrase
        open()
    }

    private func done(_ phrase: Phrase, text: String, error: Error?) {
        phrase.task = nil
        if !text.isEmpty { listener?.onFinal(text: text) }

        // « Aucune parole » est une erreur normale. Des tâches qui tombent aussitôt ouvertes, non.
        let short = Date().timeIntervalSince(phrase.openedAt) < Self.shortTask
        failures = error != nil && text.isEmpty && short ? failures + 1 : 0
        if failures >= Self.maxFailures {
            fail(error?.localizedDescription ?? "reconnaissance interrompue")
            return
        }
        if phrase === closing {
            closing = nil
            if let current, current.task == nil { begin(current) }
        } else {
            current = nil
            open()
        }
    }

    private func watch() {
        let now = Date()
        if let closing, let closedAt = closing.closedAt, now.timeIntervalSince(closedAt) > Self.finalTimeout {
            // Le résultat définitif ne vient pas : on garde ce qui était compris.
            closing.task?.cancel()
            done(closing, text: closing.text, error: nil)
        }
        guard closing == nil, let current, current.task != nil else { return }
        let paused = !current.text.isEmpty && now.timeIntervalSince(current.changedAt) > Self.pause
        if paused || now.timeIntervalSince(current.openedAt) > Self.maxTask { cut(current) }
    }

    private func fail(_ message: String) {
        let listener = listener
        reset()
        listener?.onFailed(message: message)
    }

    private func reset() {
        AudioManager.shared.remove(localAudioRenderer: self)
        timer?.cancel()
        timer = nil
        let tasks = [current?.task, closing?.task]
        current = nil
        closing = nil
        listener = nil
        failures = 0
        tasks.forEach { $0?.cancel() }
        recognizer = nil
    }

    private static func recognizer(for language: String) -> SFSpeechRecognizer? {
        guard let locale = locales[language] else { return nil }
        return SFSpeechRecognizer(locale: Locale(identifier: locale))
    }

    private static let locales = ["fr": "fr-FR", "id": "id-ID"]
    /// Apple conseille de rester sous cent expressions.
    private static let maxVocabulary = 100
    private static let tick = 0.25
    private static let pause = 0.9
    private static let maxTask = 50.0
    private static let finalTimeout = 2.0
    private static let shortTask = 1.0
    private static let maxFailures = 3
}

/// Le micro de l'appel en PCM 16 bits pour Kotlin, quand c'est Speechmatics qui transcrit.
final class KikoMicTap: AudioRenderer, @unchecked Sendable {
    private let onPcm: (KotlinByteArray, KotlinInt) -> Void

    init(onPcm: @escaping (KotlinByteArray, KotlinInt) -> Void) {
        self.onPcm = onPcm
    }

    func render(pcmBuffer: AVAudioPCMBuffer) {
        guard let buffer = pcmBuffer.monoFloat(), let samples = buffer.floatChannelData?[0] else { return }
        let pcm = (0..<Int(buffer.frameLength)).map { i in
            Int16(max(-1, min(1, samples[i])) * Float(Int16.max)).littleEndian
        }
        let data = pcm.withUnsafeBytes { Data($0) }
        onPcm(NativeBytes.shared.fromData(data: data), KotlinInt(int: Int32(buffer.format.sampleRate)))
    }
}

private extension AVAudioPCMBuffer {
    /// Copie de la première voie en flottants, quel que soit le format donné par LiveKit.
    func monoFloat() -> AVAudioPCMBuffer? {
        guard frameLength > 0,
              let format = AVAudioFormat(standardFormatWithSampleRate: self.format.sampleRate, channels: 1),
              let copy = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: frameLength),
              let out = copy.floatChannelData?[0] else { return nil }
        copy.frameLength = frameLength
        let count = Int(frameLength)
        if let input = floatChannelData?[0] {
            for i in 0..<count { out[i] = input[i * stride] }
        } else if let input = int16ChannelData?[0] {
            for i in 0..<count { out[i] = Float(input[i * stride]) / 32_768 }
        } else {
            return nil
        }
        return copy
    }
}
