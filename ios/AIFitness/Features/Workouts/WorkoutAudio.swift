import AVFoundation

enum WorkoutAudioSession {
    /// Workout sounds and demo videos play alongside the user's own music instead of
    /// stopping it (the Android player does not take audio focus either).
    static func configure() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .default, options: [.mixWithOthers])
        try? session.setActive(true)
    }

    /// True when other sound (usually the user's music) is playing; demo videos then stay silent.
    static var otherAudioPlaying: Bool {
        AVAudioSession.sharedInstance().isOtherAudioPlaying
    }
}

/// Beeps and optional spoken counting, following Mute, volume and Auto Counting.
final class WorkoutCues {
    private let speech = AVSpeechSynthesizer()
    private let engine = AVAudioEngine()
    private let node = AVAudioPlayerNode()
    private let shortBeep: AVAudioPCMBuffer?
    private let longBeep: AVAudioPCMBuffer?

    init() {
        WorkoutAudioSession.configure()
        let format = AVAudioFormat(standardFormatWithSampleRate: 44_100, channels: 1)
        shortBeep = format.flatMap { WorkoutCues.tone(hertz: 880, milliseconds: 150, format: $0) }
        longBeep = format.flatMap { WorkoutCues.tone(hertz: 1_175, milliseconds: 400, format: $0) }
        engine.attach(node)
        if let format {
            engine.connect(node, to: engine.mainMixerNode, format: format)
        }
    }

    /// The last seconds of a phase: a short beep, or the number spoken.
    func countdown(_ settings: WorkoutSettings, secondsLeft: Int) {
        guard !settings.muted else { return }
        if settings.autoCounting {
            speak(String(secondsLeft), volume: settings.volume)
        } else {
            beep(shortBeep, volume: settings.volume)
        }
    }

    /// A new phase: a long beep, or its name spoken ("Push-ups", "Rest").
    func phaseStart(_ settings: WorkoutSettings, text: String) {
        guard !settings.muted else { return }
        if settings.autoCounting {
            speak(text, volume: settings.volume)
        } else {
            beep(longBeep, volume: settings.volume)
        }
    }

    func release() {
        speech.stopSpeaking(at: .immediate)
        node.stop()
        engine.stop()
    }

    private func beep(_ buffer: AVAudioPCMBuffer?, volume: Double) {
        guard let buffer else { return }
        if !engine.isRunning {
            do { try engine.start() } catch { return }
        }
        node.volume = Float(min(max(volume, 0), 1))
        node.scheduleBuffer(buffer, at: nil, options: .interrupts, completionHandler: nil)
        if !node.isPlaying { node.play() }
    }

    private func speak(_ text: String, volume: Double) {
        let utterance = AVSpeechUtterance(string: text)
        utterance.volume = Float(min(max(volume, 0), 1))
        speech.stopSpeaking(at: .immediate)
        speech.speak(utterance)
    }

    /// A sine tone with short fades, so it doesn't click.
    private static func tone(hertz: Double, milliseconds: Int, format: AVAudioFormat) -> AVAudioPCMBuffer? {
        let sampleRate = format.sampleRate
        let frames = AVAudioFrameCount(sampleRate * Double(milliseconds) / 1000)
        guard let buffer = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: frames),
              let samples = buffer.floatChannelData?[0] else { return nil }
        buffer.frameLength = frames
        let fade = Int(sampleRate * 0.01)
        let count = Int(frames)
        for i in 0..<count {
            let envelope = min(1, Double(min(i, count - 1 - i)) / Double(max(fade, 1)))
            samples[i] = Float(sin(2 * Double.pi * hertz * Double(i) / sampleRate) * 0.6 * envelope)
        }
        return buffer
    }
}
