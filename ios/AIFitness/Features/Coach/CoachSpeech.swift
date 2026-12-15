import AVFoundation
import Observation
import Speech

/// Reads coach replies aloud and tracks which one is being read.
@Observable
final class CoachSpeaker: NSObject, AVSpeechSynthesizerDelegate {
    private(set) var speakingId: Int?
    @ObservationIgnored private let synthesizer = AVSpeechSynthesizer()

    override init() {
        super.init()
        synthesizer.delegate = self
    }

    func speak(id: Int, text: String) {
        synthesizer.stopSpeaking(at: .immediate)
        WorkoutAudioSession.configure()
        let utterance = AVSpeechUtterance(string: text)
        utterance.voice = AVSpeechSynthesisVoice(language: Locale.preferredLanguages.first)
        speakingId = id
        synthesizer.speak(utterance)
    }

    func stop() {
        speakingId = nil
        synthesizer.stopSpeaking(at: .immediate)
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        Task { @MainActor in self.speakingId = nil }
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) {
        // stop() already cleared it; a new speak() set a new id that must stay.
    }
}

/// Speech to text for the coach's mic button: live while listening, stopped by a second tap
/// or after a pause.
@Observable
final class CoachVoiceInput {
    private(set) var listening = false

    @ObservationIgnored private let engine = AVAudioEngine()
    @ObservationIgnored private var request: SFSpeechAudioBufferRecognitionRequest?
    @ObservationIgnored private var task: SFSpeechRecognitionTask?
    @ObservationIgnored private var recognizer: SFSpeechRecognizer?

    enum Failure: Error {
        case denied, unavailable
    }

    /// Starts listening; `onText` gets the words heard so far (replacing the previous call's).
    @MainActor
    func start(onText: @escaping (String) -> Void) async throws {
        guard !listening else { return }
        guard await Self.authorize() else { throw Failure.denied }
        guard let recognizer = SFSpeechRecognizer(), recognizer.isAvailable else { throw Failure.unavailable }
        self.recognizer = recognizer

        let session = AVAudioSession.sharedInstance()
        try session.setCategory(.playAndRecord, mode: .measurement, options: [.duckOthers, .defaultToSpeaker])
        try session.setActive(true, options: .notifyOthersOnDeactivation)

        let request = SFSpeechAudioBufferRecognitionRequest()
        request.shouldReportPartialResults = true
        self.request = request

        let input = engine.inputNode
        let format = input.outputFormat(forBus: 0)
        guard format.sampleRate > 0 else { throw Failure.unavailable }
        Self.feed(input, format: format, to: request)
        engine.prepare()
        try engine.start()
        listening = true

        task = recognizer.recognitionTask(with: request) { [weak self] result, error in
            let text = result?.bestTranscription.formattedString
            let done = error != nil || (result?.isFinal ?? false)
            Task { @MainActor in
                guard let self else { return }
                if let text, !text.isEmpty { onText(text) }
                if done { self.stop() }
            }
        }
    }

    func stop() {
        guard listening else { return }
        listening = false
        engine.stop()
        engine.inputNode.removeTap(onBus: 0)
        request?.endAudio()
        request = nil
        task?.finish()
        task = nil
        // Back to the app's normal sound setup (workout sounds mix with the user's music).
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        WorkoutAudioSession.configure()
    }

    /// The tap runs on the audio thread, so it is made outside the main actor.
    nonisolated private static func feed(_ input: AVAudioInputNode, format: AVAudioFormat, to request: SFSpeechAudioBufferRecognitionRequest) {
        input.removeTap(onBus: 0)
        input.installTap(onBus: 0, bufferSize: 1024, format: format) { buffer, _ in
            request.append(buffer)
        }
    }

    private static func authorize() async -> Bool {
        let speech: Bool = await withCheckedContinuation { continuation in
            SFSpeechRecognizer.requestAuthorization { status in
                continuation.resume(returning: status == .authorized)
            }
        }
        guard speech else { return false }
        return await AVAudioApplication.requestRecordPermission()
    }
}
