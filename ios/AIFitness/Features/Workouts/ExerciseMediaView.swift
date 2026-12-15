import SwiftUI
import AVFoundation
import UIKit

extension View {
    /// Starts downloading the demo videos of `exercises` in the background, in workout order,
    /// so they are ready (or partly ready) by the time each exercise comes up.
    func preloadExerciseMedia(_ exercises: [Exercise]) -> some View {
        let names = exercises.map(\.name)
        return task(id: names) {
            let videos = await ExerciseVideoRepository.shared.videos(for: names)
            await ExerciseVideoCache.shared.prefetch(videos.map(\.videoURL))
        }
    }
}

/// The picture area above an exercise. With an uploaded demo video it is a looping video
/// (running only while `playing`); without one, or when the video can't be played, it
/// shows the exercise's muscle map.
struct ExerciseMediaView: View {
    let exercise: Exercise?
    let playing: Bool
    /// Sound level of the demo video, 0 (silent) to 1.
    var volume: Double = 1
    /// Told whether the muscle map is showing, so a page can skip showing it twice.
    var onShowingMuscleMap: (Bool) -> Void = { _ in }

    // The last video is kept while the next one is looked up, so the player is not torn
    // down between sets or exercises.
    @State private var video: ExerciseVideo?
    @State private var lookedUp = false
    @State private var failedURL: URL?

    private var showVideo: Bool {
        guard let video else { return false }
        return video.videoURL != failedURL
    }

    var body: some View {
        Group {
            if showVideo, let video {
                ExerciseVideoView(
                    video: video,
                    playing: playing,
                    volume: volume,
                    onError: { failedURL = video.videoURL }
                )
            } else {
                ZStack {
                    AppColor.exercisePhotoBg
                    if let exercise {
                        // White card in the middle: the maps are drawn on white, and the
                        // player's white buttons on the right stay readable on the lavender.
                        ExerciseMuscleMap(exercise: exercise)
                            .padding(8)
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                            .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Color.white))
                            .padding(.horizontal, 72)
                            .padding(.vertical, 16)
                    }
                    if !lookedUp {
                        ProgressView().tint(.white)
                    }
                }
            }
        }
        .clipped()
        .task(id: exercise?.name) {
            if let exercise {
                video = await ExerciseVideoRepository.shared.video(for: exercise.name)
            } else {
                video = nil
            }
            lookedUp = true
        }
        .onChange(of: lookedUp && !showVideo && exercise != nil, initial: true) { _, showingMap in
            onShowingMuscleMap(showingMap)
        }
    }
}

/// The exercise's muscle picture, or the drawn diagram when it has none.
struct ExerciseMuscleMap: View {
    let exercise: Exercise

    var body: some View {
        Group {
            if let photo = WorkoutCatalog.photo(for: exercise) {
                AssetImage(name: photo, maxPixelSize: 1000)
            } else {
                MuscleDiagram(areas: exercise.focusAreas)
            }
        }
        .accessibilityElement()
        .accessibilityLabel("Muscles worked in \(exercise.name)")
    }
}

// MARK: - Video

private struct ExerciseVideoView: View {
    let video: ExerciseVideo
    let playing: Bool
    let volume: Double
    let onError: () -> Void

    @State private var buffering = true
    @State private var firstFrameOf: URL?

    var body: some View {
        ZStack {
            Color(hex: 0x111111)
            LoopingPlayerView(
                remoteURL: video.videoURL,
                playing: playing,
                volume: volume,
                onBuffering: { buffering = $0 },
                onFirstFrame: { firstFrameOf = video.videoURL },
                onError: onError
            )
            // The server's thumbnail covers the player until this clip's first frame is drawn.
            if firstFrameOf != video.videoURL, let thumbnail = video.thumbnailURL {
                AsyncImage(url: thumbnail) { image in
                    image.resizable().scaledToFit()
                } placeholder: {
                    Color.clear
                }
                .allowsHitTesting(false)
            }
            if buffering {
                ProgressView().tint(.white)
            }
        }
        .accessibilityElement()
        .accessibilityLabel("Demo video")
    }
}

/// A silent-capable, looping AVPlayer that shows the whole movement (no cropping).
private struct LoopingPlayerView: UIViewRepresentable {
    let remoteURL: URL
    let playing: Bool
    let volume: Double
    let onBuffering: (Bool) -> Void
    let onFirstFrame: () -> Void
    let onError: () -> Void

    func makeUIView(context: Context) -> PlayerUIView {
        WorkoutAudioSession.configure()
        return PlayerUIView()
    }

    func updateUIView(_ view: PlayerUIView, context: Context) {
        view.onBuffering = onBuffering
        view.onFirstFrame = onFirstFrame
        view.onError = onError
        view.load(remoteURL)
        view.setVolume(volume)
        view.setPlaying(playing)
    }

    static func dismantleUIView(_ view: PlayerUIView, coordinator: ()) {
        view.tearDown()
    }
}

private final class PlayerUIView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }

    var onBuffering: ((Bool) -> Void)?
    var onFirstFrame: (() -> Void)?
    var onError: (() -> Void)?

    private let player = AVQueuePlayer()
    private var looper: AVPlayerLooper?
    private var remote: URL?
    private var wantsToPlay = false
    private var reportedFirstFrame = false
    private var observations: [NSKeyValueObservation] = []
    private var timeObserver: Any?

    private var playerLayer: AVPlayerLayer? { layer as? AVPlayerLayer }

    init() {
        super.init(frame: .zero)
        backgroundColor = UIColor(red: 0x11 / 255, green: 0x11 / 255, blue: 0x11 / 255, alpha: 1)
        playerLayer?.player = player
        playerLayer?.videoGravity = .resizeAspect
        player.preventsDisplaySleepDuringVideoPlayback = true

        observations.append(player.observe(\.timeControlStatus, options: [.new]) { [weak self] player, _ in
            let waiting = player.timeControlStatus == .waitingToPlayAtSpecifiedRate
            DispatchQueue.main.async { self?.reportBuffering(waiting) }
        })
        observations.append(player.observe(\.currentItem?.status, options: [.new]) { [weak self] player, _ in
            let failed = player.currentItem?.status == .failed
            DispatchQueue.main.async {
                guard let self else { return }
                if failed {
                    self.onError?()
                } else {
                    self.reportBuffering(player.timeControlStatus == .waitingToPlayAtSpecifiedRate)
                }
            }
        })
        timeObserver = player.addPeriodicTimeObserver(
            forInterval: CMTime(value: 1, timescale: 10),
            queue: .main
        ) { [weak self] time in
            guard let self, !self.reportedFirstFrame, time.seconds > 0.05 else { return }
            self.reportedFirstFrame = true
            self.onFirstFrame?()
        }
    }

    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    /// Switches to another clip; the same clip keeps playing where it is.
    func load(_ url: URL) {
        guard url != remote else { return }
        remote = url
        reportedFirstFrame = false
        looper?.disableLooping()
        player.removeAllItems()
        // A clip already on the phone plays from there; otherwise it streams.
        let item = AVPlayerItem(url: ExerciseVideoCache.shared.playableURL(for: url))
        looper = AVPlayerLooper(player: player, templateItem: item)
        reportBuffering(true)
        if wantsToPlay { player.play() }
    }

    func setPlaying(_ playing: Bool) {
        wantsToPlay = playing
        if playing {
            if player.timeControlStatus == .paused { player.play() }
        } else {
            player.pause()
        }
    }

    func setVolume(_ volume: Double) {
        player.volume = Float(min(max(volume, 0), 1))
    }

    func tearDown() {
        player.pause()
        looper?.disableLooping()
        looper = nil
        player.removeAllItems()
        observations.forEach { $0.invalidate() }
        observations = []
        if let timeObserver {
            player.removeTimeObserver(timeObserver)
            self.timeObserver = nil
        }
    }

    private func reportBuffering(_ waiting: Bool) {
        let notReady = player.currentItem?.status != .readyToPlay
        onBuffering?(waiting || notReady)
    }
}

// MARK: - Drawn muscle diagram

private enum Muscle: CaseIterable {
    case delts, chest, abs, biceps, forearms, quads, shins, upperBack, lowerBack, triceps, glutes, hamstrings, calves
}

private extension FocusArea {
    var muscles: Set<Muscle> {
        switch self {
        case .fullBody: return Set(Muscle.allCases)
        case .chest: return [.chest]
        case .back: return [.upperBack, .lowerBack]
        case .shoulders: return [.delts]
        case .arms: return [.biceps, .triceps, .forearms]
        case .abs: return [.abs]
        case .legs: return [.quads, .glutes, .hamstrings]
        case .calves: return [.calves, .shins]
        }
    }
}

/// Front and back body outline with the muscles of `areas` filled in `highlight`.
/// "Full Body" only lights everything when it is the exercise's only area.
struct MuscleDiagram: View {
    let areas: [FocusArea]
    var highlight: Color = AppColor.workoutAccent
    var base: Color = Color(hex: 0xC9C9CF)

    var body: some View {
        Canvas { context, size in
            let specific = areas.filter { $0 != .fullBody }
            let active = Set((specific.isEmpty ? areas : specific).flatMap(\.muscles))
            // Each figure lives in a 100 x 200 box; two figures side by side.
            let unit = min(size.width / 220, size.height / 200)
            let figureWidth = 100 * unit
            let gap = size.width - figureWidth * 2
            let top = (size.height - 200 * unit) / 2
            let figure = Figure(context: context, unit: unit, active: active, highlight: highlight, base: base)
            figure.draw(origin: CGPoint(x: gap / 3, y: top), front: true)
            figure.draw(origin: CGPoint(x: gap / 3 * 2 + figureWidth, y: top), front: false)
        }
        .accessibilityHidden(true)
    }

    private struct Figure {
        let context: GraphicsContext
        let unit: CGFloat
        let active: Set<Muscle>
        let highlight: Color
        let base: Color

        func draw(origin: CGPoint, front: Bool) {
            func color(_ m: Muscle?) -> Color {
                if let m, active.contains(m) { return highlight }
                return base
            }
            func rect(_ x: CGFloat, _ y: CGFloat, _ w: CGFloat, _ h: CGFloat, _ r: CGFloat, _ m: Muscle?) {
                let frame = CGRect(x: origin.x + x * unit, y: origin.y + y * unit, width: w * unit, height: h * unit)
                context.fill(Path(roundedRect: frame, cornerRadius: r * unit), with: .color(color(m)))
            }
            func oval(_ cx: CGFloat, _ cy: CGFloat, _ w: CGFloat, _ h: CGFloat, _ m: Muscle?) {
                let frame = CGRect(x: origin.x + (cx - w / 2) * unit, y: origin.y + (cy - h / 2) * unit, width: w * unit, height: h * unit)
                context.fill(Path(ellipseIn: frame), with: .color(color(m)))
            }
            func mirror(_ block: (CGFloat) -> Void) {
                block(-1)
                block(1)
            }

            // Head and neck
            oval(50, 12, 16, 20, nil)
            rect(45, 20, 10, 9, 3, nil)
            // Torso background
            rect(34, 28, 32, 56, 9, nil)
            // Shoulders
            mirror { s in oval(50 + s * 18, 34, 14, 13, .delts) }
            // Arms
            mirror { s in rect(50 + s * 22 - 4, 40, 8, 26, 4, front ? .biceps : .triceps) }
            mirror { s in rect(50 + s * 24 - 3.5, 67, 7, 26, 3.5, .forearms) }
            mirror { s in oval(50 + s * 24.5, 97, 7, 8, nil) }
            if front {
                mirror { s in oval(50 + s * 8, 40, 15, 13, .chest) }
                rect(43, 49, 14, 32, 4, .abs)
            } else {
                rect(37, 31, 26, 26, 7, .upperBack)
                rect(42, 58, 16, 22, 5, .lowerBack)
            }
            // Hips
            rect(36, 80, 28, 16, 7, nil)
            if !front {
                mirror { s in oval(50 + s * 7, 89, 14, 13, .glutes) }
            }
            // Legs
            mirror { s in rect(50 + s * 7.5 - 6.5, 95, 13, 48, 6, front ? .quads : .hamstrings) }
            mirror { s in rect(50 + s * 7.5 - 5, 145, 10, 44, 5, front ? .shins : .calves) }
            mirror { s in oval(50 + s * 8.5, 193, 11, 6, nil) }
        }
    }
}
