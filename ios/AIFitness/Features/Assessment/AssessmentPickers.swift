import SwiftUI

// MARK: - Weight ruler

/// Horizontal ruler with a fixed cursor in the middle: drag or fling it and it snaps to
/// whole units (the Android `WeightRuler`).
struct WeightRuler: View {
    @Binding var value: Int
    let range: ClosedRange<Int>

    /// Unit under the cursor, fractional while dragging or settling.
    @State private var position: Double = 0
    @State private var dragStart: Double?

    private let minorSpacing: CGFloat = 10
    private let subTicksPerUnit = 10
    private var unitSpacing: CGFloat { minorSpacing * CGFloat(subTicksPerUnit) }

    var body: some View {
        RulerCanvas(position: position, range: range, minorSpacing: minorSpacing, subTicksPerUnit: subTicksPerUnit)
            .frame(maxWidth: .infinity)
            .frame(height: 148)
            .contentShape(Rectangle())
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { gesture in
                        if dragStart == nil { dragStart = position }
                        let start = dragStart ?? position
                        let moved = clamp(start - Double(gesture.translation.width / unitSpacing))
                        position = moved
                        let snapped = Int(moved.rounded())
                        if snapped != value { value = snapped }
                    }
                    .onEnded { gesture in
                        let start = dragStart ?? position
                        dragStart = nil
                        let target = clamp((start - Double(gesture.predictedEndTranslation.width / unitSpacing)).rounded())
                        value = Int(target)
                        withAnimation(.spring(response: 0.5, dampingFraction: 0.86)) {
                            position = target
                        }
                    }
            )
            .onAppear { position = Double(value) }
            .accessibilityElement()
            .accessibilityLabel("Weight")
            .accessibilityValue("\(value)")
            .accessibilityAdjustableAction { direction in
                switch direction {
                case .increment: step(by: 1)
                case .decrement: step(by: -1)
                @unknown default: break
                }
            }
    }

    private func clamp(_ v: Double) -> Double {
        min(max(v, Double(range.lowerBound)), Double(range.upperBound))
    }

    private func step(by delta: Int) {
        let next = Int(clamp(Double(value + delta)))
        value = next
        withAnimation(.easeOut(duration: 0.2)) { position = Double(next) }
    }
}

/// Draws the ticks, labels and cursor for a fractional `position`; animatable so the
/// snap after a fling is smooth.
private struct RulerCanvas: View, Animatable {
    var position: Double
    let range: ClosedRange<Int>
    let minorSpacing: CGFloat
    let subTicksPerUnit: Int

    var animatableData: Double {
        get { position }
        set { position = newValue }
    }

    var body: some View {
        Canvas { context, size in
            let centerX = size.width / 2
            let cursorWidth: CGFloat = 14
            let cursorHeight: CGFloat = 114
            let rulerCenterY = cursorHeight / 2
            let majorHeight: CGFloat = 58
            let midHeight: CGFloat = 46
            let minorHeight: CGFloat = 24
            let minorColor = Color(hex: 0xD5D5D8)
            let majorColor = Color(hex: 0xB8B8BC)

            let centerSub = position * Double(subTicksPerUnit)
            let halfVisible = Int((centerX / minorSpacing).rounded(.up)) + 4
            let firstSub = Int(centerSub.rounded(.down)) - halfVisible
            let lastSub = Int(centerSub.rounded(.up)) + halfVisible

            for sub in firstSub...lastSub {
                let x = centerX + CGFloat(Double(sub) - centerSub) * minorSpacing
                if x < -minorSpacing || x > size.width + minorSpacing { continue }
                let isMajor = DayMath.floorMod(sub, subTicksPerUnit) == 0
                let isMid = !isMajor && DayMath.floorMod(sub, subTicksPerUnit / 2) == 0
                let height = isMajor ? majorHeight : (isMid ? midHeight : minorHeight)
                var line = Path()
                line.move(to: CGPoint(x: x, y: rulerCenterY - height / 2))
                line.addLine(to: CGPoint(x: x, y: rulerCenterY + height / 2))
                context.stroke(
                    line,
                    with: .color(isMajor || isMid ? majorColor : minorColor),
                    style: StrokeStyle(lineWidth: isMajor || isMid ? 3 : 1.8, lineCap: .round)
                )
                if isMajor && abs(x - centerX) > 26 {
                    let label = Int((Double(sub) / Double(subTicksPerUnit)).rounded(.down))
                    if range.contains(label) {
                        context.draw(
                            Text("\(label)")
                                .font(.custom(AppFont.name(for: .bold), fixedSize: 12))
                                .foregroundStyle(AppColor.textSecondary),
                            at: CGPoint(x: x, y: rulerCenterY + majorHeight / 2 + 18),
                            anchor: .center
                        )
                    }
                }
            }

            let cursor = Path(
                roundedRect: CGRect(x: centerX - cursorWidth / 2, y: 0, width: cursorWidth, height: cursorHeight),
                cornerRadius: 7
            )
            context.fill(cursor, with: .color(AppColor.brandPrimary))
        }
    }
}

// MARK: - Age wheel

/// Vertical number wheel with a highlighted pill in the middle (the Android `AgePicker`).
struct AgePicker: View {
    @Binding var age: Int
    let range: ClosedRange<Int>

    @State private var position: Double
    @State private var dragStart: Double?

    private let itemHeight: CGFloat = 96

    init(age: Binding<Int>, range: ClosedRange<Int>) {
        _age = age
        self.range = range
        // Start on the current age, so the first frame doesn't draw the wheel at 0.
        _position = State(initialValue: Double(age.wrappedValue))
    }

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 42, style: .continuous)
                .fill(AppColor.brandPrimary)
                .frame(width: 288, height: 130)
            AgeWheel(position: position, range: range, itemHeight: itemHeight)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .clipped()
        .contentShape(Rectangle())
        .gesture(
            DragGesture(minimumDistance: 0)
                .onChanged { gesture in
                    if dragStart == nil { dragStart = position }
                    let start = dragStart ?? position
                    let moved = clamp(start - Double(gesture.translation.height / itemHeight))
                    position = moved
                    let snapped = Int(moved.rounded())
                    if snapped != age { age = snapped }
                }
                .onEnded { gesture in
                    let start = dragStart ?? position
                    dragStart = nil
                    let target = clamp((start - Double(gesture.predictedEndTranslation.height / itemHeight)).rounded())
                    age = Int(target)
                    withAnimation(.spring(response: 0.45, dampingFraction: 0.78)) {
                        position = target
                    }
                }
        )
        .onAppear { position = Double(age) }
        .accessibilityElement()
        .accessibilityLabel("Age")
        .accessibilityValue("\(age)")
        .accessibilityAdjustableAction { direction in
            switch direction {
            case .increment: step(by: 1)
            case .decrement: step(by: -1)
            @unknown default: break
            }
        }
    }

    private func clamp(_ v: Double) -> Double {
        min(max(v, Double(range.lowerBound)), Double(range.upperBound))
    }

    private func step(by delta: Int) {
        let next = Int(clamp(Double(age + delta)))
        age = next
        withAnimation(.easeOut(duration: 0.2)) { position = Double(next) }
    }
}

private struct AgeWheel: View, Animatable {
    var position: Double
    let range: ClosedRange<Int>
    let itemHeight: CGFloat

    var animatableData: Double {
        get { position }
        set { position = newValue }
    }

    private static let visibleRange = 4

    var body: some View {
        // Clamped: a spring can overshoot either end, and first...last must stay a valid range.
        let center = min(max(Int(position.rounded()), range.lowerBound), range.upperBound)
        let first = max(range.lowerBound, center - Self.visibleRange)
        let last = min(range.upperBound, center + Self.visibleRange)
        ZStack {
            ForEach(Array(first...last), id: \.self) { value in
                label(for: value)
            }
        }
    }

    private func label(for value: Int) -> some View {
        let distance = Double(value) - position
        let absDist = abs(distance)
        let tNear = min(max(absDist, 0), 1)
        let tFar = min(max(absDist - 1, 0), 1)
        let size = absDist <= 1 ? lerp(112, 54, tNear) : lerp(54, 26, tFar)
        let weight: Font.Weight = absDist < 0.45 ? .heavy : (absDist < 1.2 ? .bold : .semibold)
        let colorT = min(max(absDist / 0.62, 0), 1)
        let alpha = 1 - min(max((absDist - 2.2) / 1.6, 0), 1)
        return Text("\(value)")
            .font(.custom(AppFont.name(for: weight), fixedSize: CGFloat(size)))
            .foregroundStyle(mix(colorT).opacity(alpha))
            .offset(y: CGFloat(distance) * itemHeight)
            .accessibilityHidden(true)
    }

    private func lerp(_ a: Double, _ b: Double, _ t: Double) -> Double {
        a + (b - a) * t
    }

    /// White in the pill, light grey away from it.
    private func mix(_ t: Double) -> Color {
        let grey = 0xD6 / 255.0
        let grey2 = 0xD8 / 255.0
        return Color(.sRGB, red: 1 + (grey - 1) * t, green: 1 + (grey - 1) * t, blue: 1 + (grey2 - 1) * t, opacity: 1)
    }
}
