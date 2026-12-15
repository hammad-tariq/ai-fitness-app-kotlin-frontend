import SwiftUI

/// The exercise player: countdown, work sets, rests and the result.
struct WorkoutPlayerView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router
    @Environment(WorkoutFlow.self) private var flow
    @Environment(\.scenePhase) private var scenePhase

    @State private var showMusic = false
    @State private var confirmLeave = false
    @State private var resumeAfterDialog = false
    /// Checked once: when the user's own music is already playing, the demo video stays silent.
    @State private var otherAudio = WorkoutAudioSession.otherAudioPlaying

    var body: some View {
        if let state = flow.player {
            content(state)
        } else {
            Color.clear // Gone (deleted or finished): the page is on its way out.
        }
    }

    private struct TickKey: Equatable {
        let phase: PlayerPhase
        let step: Int
        let paused: Bool
        let active: Bool
    }

    private struct CueKey: Equatable {
        let phase: PlayerPhase
        let step: Int
        let remaining: Int
    }

    @ViewBuilder
    private func content(_ state: PlayerState) -> some View {
        let settings = flow.settings
        let exercise = state.exercise

        WorkoutTopBar(title: "Exercise", onBack: requestLeave)
        ZStack(alignment: .trailing) {
            // Demo video of the current exercise; it follows Pause / Resume.
            ExerciseMediaView(
                exercise: exercise,
                playing: state.phase == .work && !state.paused,
                // Same Mute / volume as the beeps and voice in Workout setting.
                volume: settings.muted || otherAudio ? 0 : settings.volume
            )
            VStack(spacing: 22) {
                HeaderIcon(icon: "ic_hexagon_settings", label: "Workout Setting") {
                    pauseThen { router.push(.workoutSettings) }
                }
                HeaderIcon(icon: "ic_music_note", label: "Background Music") { showMusic = true }
                HeaderIcon(icon: "ic_info", label: "Instruction") {
                    if let exercise { pauseThen { router.push(.instruction(exercise.id)) } }
                }
            }
            .padding(.trailing, 20)
        }
        .frame(height: 240)

        VStack(spacing: 0) {
            switch state.phase {
            case .ready, .rest:
                Text(state.phase == .ready ? "READY TO GO!" : "REST")
                    .appFont(24, .black)
                    .foregroundStyle(AppColor.workoutAccent)
                Text(nextLabel(state))
                    .appFont(15)
                    .foregroundStyle(AppColor.textSecondary)
                    .multilineTextAlignment(.center)
                BigClock(seconds: state.remaining)
                    .padding(.top, 10)
            case .work:
                Text(exercise?.name ?? "")
                    .appFont(19)
                    .foregroundStyle(AppColor.titleDark)
                    .multilineTextAlignment(.center)
                Text("Set \(state.set) of \(state.sets)")
                    .appFont(13)
                    .foregroundStyle(AppColor.textSecondary)
                BigClock(seconds: state.remaining)
            case .done:
                Text("WELL DONE!")
                    .appFont(26, .black)
                    .foregroundStyle(AppColor.workoutAccent)
                Text(state.countsAsDone ? "You completed \(state.title)" : "You ended \(state.title) early")
                    .appFont(15)
                    .foregroundStyle(AppColor.titleDark)
                    .multilineTextAlignment(.center)
                    .padding(.top, 6)
                // What was actually done, not the planned length.
                Text("\((state.workedSeconds + 30) / 60) min | \(Int(state.workedKcal.rounded())) kcal | \(state.stepCount - state.skippedSteps.count) of \(state.stepCount) sets")
                    .appFont(13)
                    .foregroundStyle(AppColor.textSecondary)
                if state.planSessionIndex != nil && !state.countsAsDone {
                    Text("Most sets were skipped, so this session isn't ticked off your plan.")
                        .appFont(13)
                        .foregroundStyle(AppColor.textSecondary)
                        .multilineTextAlignment(.center)
                        .padding(.top, 8)
                }
            }
        }
        .padding(.horizontal, 24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .accessibilityElement(children: .combine)

        controls(state)
            .sheet(isPresented: $showMusic) { MusicSheet() }
            .alert("Leave this workout?", isPresented: $confirmLeave) {
                Button("Leave", role: .destructive) { leave() }
                Button("Keep going", role: .cancel) {
                    if resumeAfterDialog, let current = flow.player {
                        update(current.withPaused(false))
                    }
                }
            } message: {
                Text("The sets you've done are saved in your activity, but the workout ends here.")
            }
            // One tick per second, timed against the clock so it doesn't drift, and only while
            // the app is on screen. A new phase, Skip, Previous or Pause restarts it, so each
            // phase gets a full first second.
            .task(id: TickKey(phase: state.phase, step: state.step, paused: state.paused, active: scenePhase == .active)) {
                await runTimer()
            }
            // Sounds: count the last three seconds, announce each new phase.
            .onChange(of: CueKey(phase: state.phase, step: state.step, remaining: state.remaining)) { _, key in
                guard let current = flow.player, !current.paused, key.phase != .done,
                      (1...3).contains(key.remaining), key.remaining < current.phaseLength else { return }
                flow.cues.countdown(flow.settings, secondsLeft: key.remaining)
            }
            .task(id: PhaseKey(phase: state.phase, step: state.step)) {
                announcePhase()
            }
            // Leaving the app mid-exercise pauses it, so the user comes back to a paused set.
            .onChange(of: scenePhase) { _, phase in
                if phase == .background, let current = flow.player, current.phase == .work, !current.paused {
                    update(current.withPaused(true))
                }
            }
            .onChange(of: state.isInProgress, initial: true) { _, inProgress in
                SwipeBack.blocked = inProgress
            }
            .onDisappear {
                SwipeBack.blocked = false
                // Swiped back before starting or after finishing: the player is gone for good.
                if !router.path.contains(.player) { flow.closePlayer() }
            }
            .onAppear {
                SwipeBack.blocked = flow.player?.isInProgress ?? false
                // Keep fetching the coming exercises' videos.
                prefetchUpcoming(state)
            }
            .onChange(of: state.exerciseIndex) { _, _ in
                if let current = flow.player { prefetchUpcoming(current) }
            }
    }

    private struct PhaseKey: Equatable {
        let phase: PlayerPhase
        let step: Int
    }

    @ViewBuilder
    private func controls(_ state: PlayerState) -> some View {
        switch state.phase {
        case .ready, .rest:
            WorkoutPrimaryButton(title: "Skip") { update(state.advance(flow.settings)) }
                .frame(width: 168)
                .padding(.bottom, 50)
        case .done:
            WorkoutPrimaryButton(title: "Finish", action: leave)
                .frame(width: 168)
                .padding(.bottom, 50)
        case .work:
            VStack(spacing: 36) {
                PauseBar(state: state) { update(state.togglePaused()) }
                HStack {
                    StepButton(title: "Previous", icon: "ic_skip_previous", iconFirst: true, enabled: state.step > 0) {
                        update(state.previous())
                    }
                    Spacer()
                    StepButton(title: "Skip", icon: "ic_skip_next", iconFirst: false) {
                        update(state.skip(flow.settings))
                    }
                }
            }
            .padding(.horizontal, 44)
            .padding(.bottom, 36)
        }
    }

    private func nextLabel(_ state: PlayerState) -> String {
        guard state.phase == .rest else { return state.exercise?.name ?? "" }
        let next = state.nextStepState
        return "Next: \(next.exercise?.name ?? "") (Set \(next.set) of \(state.sets))"
    }

    private func update(_ next: PlayerState) {
        flow.updatePlayer(next, model: model)
    }

    private func runTimer() async {
        guard scenePhase == .active, let start = flow.player, !start.paused, start.phase != .done else { return }
        let clock = ContinuousClock()
        var next = clock.now + .seconds(1)
        while !Task.isCancelled {
            do {
                try await clock.sleep(until: next, tolerance: .milliseconds(50))
            } catch {
                return
            }
            next = next + .seconds(1)
            guard let current = flow.player, !current.paused, current.phase != .done else { return }
            update(current.tick(flow.settings))
        }
    }

    private func announcePhase() {
        guard let state = flow.player else { return }
        let text: String
        switch state.phase {
        case .ready: text = "Ready to go!"
        case .work: text = state.exercise?.name ?? ""
        case .rest: text = "Rest"
        case .done: text = "Well done!"
        }
        flow.cues.phaseStart(flow.settings, text: text)
    }

    private func prefetchUpcoming(_ state: PlayerState) {
        let upcoming = Array(state.exercises.dropFirst(state.exerciseIndex))
        Task {
            let videos = await ExerciseVideoRepository.shared.videos(for: upcoming.map(\.name))
            await ExerciseVideoCache.shared.prefetch(videos.map(\.videoURL))
        }
    }

    /// Pauses a running set before opening another page.
    private func pauseThen(_ action: () -> Void) {
        if let state = flow.player, state.phase == .work, !state.paused {
            update(state.withPaused(true))
        }
        action()
    }

    /// Leaving ends the workout (only the sets done so far stay in the history), so once it
    /// has started, Back pauses and asks first.
    private func requestLeave() {
        guard let state = flow.player, state.isInProgress else {
            leave()
            return
        }
        resumeAfterDialog = !state.paused
        if !state.paused { update(state.withPaused(true)) }
        confirmLeave = true
    }

    private func leave() {
        SwipeBack.blocked = false
        flow.closePlayer()
        router.pop()
    }
}

private struct BigClock: View {
    let seconds: Int

    var body: some View {
        Text(formatClock(seconds))
            .appFont(52, .black)
            .foregroundStyle(Color.black)
            .monospacedDigit()
            .contentTransition(.numericText(countsDown: true))
            .accessibilityLabel("\(seconds) seconds left")
    }
}

/// Grey bar that fills with the set's progress; tapping it pauses or resumes.
private struct PauseBar: View {
    let state: PlayerState
    let onTap: () -> Void

    var body: some View {
        let fraction = state.phaseLength > 0 ? 1 - Double(state.remaining) / Double(state.phaseLength) : 0
        Button(action: onTap) {
            GeometryReader { proxy in
                ZStack(alignment: .leading) {
                    AppColor.chipBg
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(AppColor.workoutAccent)
                        .frame(width: proxy.size.width * min(max(fraction, 0), 1))
                        .animation(.linear(duration: 0.9), value: fraction)
                    Text(state.paused ? "Resume" : "Pause")
                        .appFont(15, .bold)
                        .foregroundStyle(AppColor.titleDark)
                        .frame(maxWidth: .infinity)
                }
            }
            .frame(height: 56)
            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(state.paused ? "Resume" : "Pause")
    }
}

private struct HeaderIcon: View {
    let icon: String
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            AppIcon(name: icon, size: 24, color: .white)
                .frame(width: 36, height: 36)
                .contentShape(Circle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

private struct StepButton: View {
    let title: String
    let icon: String
    let iconFirst: Bool
    var enabled = true
    let action: () -> Void

    var body: some View {
        let color = enabled ? AppColor.titleDark : AppColor.titleDark.opacity(0.35)
        Button(action: action) {
            HStack(spacing: 4) {
                if iconFirst { AppIcon(name: icon, size: 14, color: color) }
                Text(title)
                    .appFont(12, .bold)
                    .foregroundStyle(color)
                if !iconFirst { AppIcon(name: icon, size: 14, color: color) }
            }
            .padding(.horizontal, 14)
            .frame(height: 36)
            .background(RoundedRectangle(cornerRadius: 8, style: .continuous).fill(Color.white))
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}
