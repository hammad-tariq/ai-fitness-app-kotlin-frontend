import SwiftUI
import PhotosUI

let scanPurple = Color(hex: 0x635BFF)

/// Camera, analysis and result of one food scan, shown full screen.
struct ScanFlowView: View {
    /// Called after the scan was added to the log.
    let onLogged: () -> Void
    let onClose: () -> Void

    @Environment(AppModel.self) private var model

    private enum Step: Equatable {
        case camera
        case analyzing(UIImage)
        case result(UIImage, FoodScanAnalyzeResult)
    }

    @State private var step: Step = .camera
    @State private var camera = CameraController()
    @State private var cameraReady = false
    @State private var cameraAccess = CameraController.access
    @State private var cameraFailed = false
    @State private var capturing = false
    @State private var pickedItem: PhotosPickerItem?
    @State private var saving = false
    @State private var retrying = false
    @State private var message: String?

    var body: some View {
        ZStack {
            switch step {
            case .camera:
                cameraContent(preview: nil, analyzing: false)
            case .analyzing(let image):
                cameraContent(preview: image, analyzing: true)
            case .result(let image, let result):
                ScanResultView(
                    image: image,
                    result: result,
                    busy: saving || retrying,
                    onBack: { step = .camera },
                    onAddToLog: { addToLog(result) },
                    onRetryNutrition: { retryNutrition(image: image, result: result) }
                )
            }
        }
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
            Button("OK", role: .cancel) {}
        }
        .task {
            if cameraAccess == .undetermined {
                _ = await CameraController.requestAccess()
                cameraAccess = CameraController.access
            }
            if cameraAccess == .granted {
                cameraReady = await camera.start()
                cameraFailed = !cameraReady
            }
        }
        .onDisappear { camera.stop() }
        .onChange(of: pickedItem) { _, item in
            guard let item else { return }
            pickedItem = nil
            Task {
                // The picked photo may have to be downloaded from iCloud first.
                guard let data = try? await item.loadTransferable(type: Data.self) else {
                    message = "Could not analyze this image. Try again."
                    return
                }
                analyze(data)
            }
        }
    }

    // MARK: Camera

    private func cameraContent(preview: UIImage?, analyzing: Bool) -> some View {
        ZStack {
            Color.black.ignoresSafeArea()
            if let preview {
                Image(uiImage: preview)
                    .resizable()
                    .scaledToFill()
                    .ignoresSafeArea()
            } else if cameraAccess == .granted && cameraReady {
                CameraPreview(session: camera.session)
                    .ignoresSafeArea()
            } else {
                Color(hex: 0x1A1A1E).ignoresSafeArea()
                VStack(spacing: 14) {
                    Text(cameraAccess == .denied
                         ? "Camera permission is needed to scan food."
                         : cameraFailed
                            ? "The camera can't be opened right now. You can still pick a photo from your gallery."
                            : "")
                        .appFont(14)
                        .foregroundStyle(.white)
                        .multilineTextAlignment(.center)
                    if cameraAccess == .denied {
                        Button("Open Settings") {
                            if let url = URL(string: UIApplication.openSettingsURLString) {
                                UIApplication.shared.open(url)
                            }
                        }
                        .appFont(14, .bold)
                        .foregroundStyle(scanPurple)
                    }
                }
                .padding(.horizontal, 32)
            }
            Color.black.opacity(0.18).ignoresSafeArea().allowsHitTesting(false)

            VStack(spacing: 0) {
                HStack(spacing: 12) {
                    Button {
                        if analyzing { step = .camera } else { onClose() }
                    } label: {
                        AppIcon(name: "ic_back_chevron", size: 18, color: AppColor.titleDark)
                            .frame(width: 40, height: 40)
                            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color.white))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Back")
                    Text("Scan Your Food")
                        .appFont(18, .bold)
                        .foregroundStyle(.white)
                    Spacer()
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)

                Spacer()
                ZStack {
                    ScanCorners()
                    if analyzing { ScanLine() }
                }
                .aspectRatio(1, contentMode: .fit)
                .padding(.horizontal, 36)
                if analyzing {
                    Text("Analyzing image.....")
                        .appFont(14)
                        .foregroundStyle(.white)
                        .padding(.top, 14)
                }
                Spacer()

                HStack {
                    PhotosPicker(selection: $pickedItem, matching: .images) {
                        AppIcon(name: "ic_gallery", size: 20, color: AppColor.titleDark)
                            .frame(width: 44, height: 44)
                            .background(Circle().fill(Color.white))
                    }
                    .disabled(analyzing)
                    .accessibilityLabel("Gallery")
                    Spacer()
                    Button(action: capture) {
                        Circle()
                            .fill(Color.white)
                            .frame(width: 62, height: 62)
                            .padding(5)
                            .overlay(Circle().stroke(scanPurple, lineWidth: 4))
                    }
                    .buttonStyle(.plain)
                    .disabled(analyzing || capturing || !cameraReady)
                    .opacity(cameraReady || analyzing ? 1 : 0.5)
                    .accessibilityLabel("Take photo")
                    Spacer()
                    Color.clear.frame(width: 44, height: 44)
                }
                .padding(.horizontal, 24)
                .padding(.bottom, 24)
            }
        }
        .preferredColorScheme(.dark)
    }

    private func capture() {
        guard !capturing else { return }
        capturing = true
        Task {
            defer { capturing = false }
            do {
                analyze(try await camera.capture())
            } catch {
                message = error.localizedDescription
            }
        }
    }

    // MARK: Analysis

    private func analyze(_ data: Data) {
        guard let prepared = FoodPhotos.prepareUpload(data) else {
            message = "Could not analyze this image. Try again."
            return
        }
        step = .analyzing(prepared.preview)
        Task {
            do {
                let result = try await FoodScanApi().analyze(jpeg: prepared.jpeg, clientId: model.clientId)
                // Only if the user is still waiting for this photo.
                if case .analyzing(let image) = step, image === prepared.preview {
                    step = .result(prepared.preview, result)
                }
            } catch {
                guard !error.isCancellation else { return }
                message = ApiError.message(for: error)
                step = .camera
            }
        }
    }

    private func retryNutrition(image: UIImage, result: FoodScanAnalyzeResult) {
        guard !retrying else { return }
        retrying = true
        Task {
            defer { retrying = false }
            let updated = await FoodScanApi().completeNutrition(result)
            guard case .result(let shown, let current) = step, shown === image, current == result else { return }
            step = .result(image, updated)
            if !updated.hasNutrition {
                message = "Still no nutrition facts for this food. Try again later or take a new photo."
            }
        }
    }

    private func addToLog(_ result: FoodScanAnalyzeResult) {
        // A result without calories can't be logged (it would count as 0 kcal).
        guard !saving, result.hasNutrition else { return }
        saving = true
        Task {
            defer { saving = false }
            do {
                try await FoodScanApi().addToLog(result, clientId: model.clientId)
                onLogged()
            } catch {
                message = ApiError.message(for: error)
            }
        }
    }
}

/// White corner brackets around the area to aim at.
private struct ScanCorners: View {
    var body: some View {
        GeometryReader { proxy in
            let w = proxy.size.width
            let h = proxy.size.height
            let arm: CGFloat = 26
            Path { path in
                path.move(to: CGPoint(x: 0, y: arm)); path.addLine(to: .zero); path.addLine(to: CGPoint(x: arm, y: 0))
                path.move(to: CGPoint(x: w - arm, y: 0)); path.addLine(to: CGPoint(x: w, y: 0)); path.addLine(to: CGPoint(x: w, y: arm))
                path.move(to: CGPoint(x: 0, y: h - arm)); path.addLine(to: CGPoint(x: 0, y: h)); path.addLine(to: CGPoint(x: arm, y: h))
                path.move(to: CGPoint(x: w - arm, y: h)); path.addLine(to: CGPoint(x: w, y: h)); path.addLine(to: CGPoint(x: w, y: h - arm))
            }
            .stroke(Color.white, style: StrokeStyle(lineWidth: 3, lineCap: .square))
        }
        .accessibilityHidden(true)
    }
}

/// A band sweeping up and down while the photo is analyzed.
private struct ScanLine: View {
    @State private var down = false

    var body: some View {
        GeometryReader { proxy in
            LinearGradient(colors: [scanPurple.opacity(0), scanPurple.opacity(0.55)], startPoint: .top, endPoint: .bottom)
                .frame(height: 70)
                .offset(y: down ? proxy.size.height - 70 : 0)
        }
        .clipped()
        .onAppear {
            withAnimation(.easeInOut(duration: 1.4).repeatForever(autoreverses: true)) { down = true }
        }
        .accessibilityHidden(true)
    }
}

// MARK: - Result

private struct ScanResultView: View {
    let image: UIImage
    let result: FoodScanAnalyzeResult
    let busy: Bool
    let onBack: () -> Void
    let onAddToLog: () -> Void
    let onRetryNutrition: () -> Void

    private let tagBg = Color(hex: 0xEBE8FE)
    private let sectionBg = Color(hex: 0xF3F0FF)

    var body: some View {
        ZStack(alignment: .bottom) {
            Color(hex: 0xF7F7FB).ignoresSafeArea()
            ScrollView {
                VStack(spacing: 0) {
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFill()
                        .frame(height: 250)
                        .frame(maxWidth: .infinity)
                        .clipped()
                        .accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: 14) {
                        summaryCard
                        if !result.hasNutrition {
                            VStack(alignment: .leading, spacing: 4) {
                                Text("Nutrition facts not found")
                                    .appFont(14, .bold)
                                    .foregroundStyle(AppColor.titleDark)
                                Text("We recognized the food but couldn't get its calories this time. Check your connection and tap Retry.")
                                    .appFont(13)
                                    .foregroundStyle(AppColor.textSecondary)
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, 14)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(Color(hex: 0xFFF4E0)))
                        }
                        section(title: "Calories per Item") {
                            ForEach(result.items) { item in
                                KeyValueRow(label: item.name, value: kcalText(item.kcal, known: item.kcal > 0))
                            }
                            KeyValueRow(label: "Total Calories", value: kcalText(result.totalKcal, known: result.hasNutrition), bold: true)
                        }
                        section(title: "Nutritional Breakdown") {
                            KeyValueRow(label: "Protein", value: gramsText(result.macros.proteinG))
                            KeyValueRow(label: "Carbs", value: gramsText(result.macros.carbsG))
                            KeyValueRow(label: "Fat", value: gramsText(result.macros.fatG))
                            KeyValueRow(label: "Fiber", value: gramsText(result.macros.fiberG))
                        }
                        if let disclaimer = result.disclaimer {
                            Text(disclaimer)
                                .appFont(12)
                                .foregroundStyle(AppColor.textSecondary)
                        }
                    }
                    .padding(.horizontal, 16)
                    .offset(y: -28)
                    .padding(.bottom, 88)
                }
            }
            .ignoresSafeArea(edges: .top)

            // Back button over the photo.
            VStack {
                HStack(spacing: 12) {
                    Button(action: onBack) {
                        AppIcon(name: "ic_back_chevron", size: 18, color: AppColor.titleDark)
                            .frame(width: 40, height: 40)
                            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color.white))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Back")
                    Text("Scan Your Food")
                        .appFont(18, .bold)
                        .foregroundStyle(.white)
                        .shadow(color: .black.opacity(0.4), radius: 3)
                    Spacer()
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                Spacer()
            }

            PrimaryButton(
                title: result.hasNutrition ? "Add to log" : "Retry",
                background: scanPurple,
                cornerRadius: 16,
                enabled: !busy,
                action: result.hasNutrition ? onAddToLog : onRetryNutrition
            )
            .padding(.horizontal, 20)
            .padding(.vertical, 16)

            if busy {
                Color.black.opacity(0.25).ignoresSafeArea()
                ProgressView().tint(scanPurple).frame(maxHeight: .infinity)
            }
        }
        .preferredColorScheme(.light)
    }

    private var summaryCard: some View {
        VStack(alignment: .leading, spacing: 0) {
            if let tag = displayTag(result.tag) {
                Text(tag)
                    .appFont(11, .bold)
                    .foregroundStyle(scanPurple)
                    .lineLimit(2)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                    .background(Capsule().fill(tagBg))
                    .padding(.bottom, 12)
            }
            HStack(alignment: .top, spacing: 10) {
                Text(result.title)
                    .appFont(20, .bold)
                    .foregroundStyle(AppColor.titleDark)
                    .lineLimit(2)
                    .frame(maxWidth: .infinity, alignment: .leading)
                Text(kcalText(result.totalKcal, known: result.hasNutrition))
                    .appFont(18, .bold)
                    .foregroundStyle(scanPurple)
            }
            Text("\(formatNumber(result.servings)) serving (\(formatNumber(result.totalGrams))g)")
                .appFont(14)
                .foregroundStyle(AppColor.titleDark)
                .padding(.top, 8)
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .fill(Color.white)
                .shadow(color: .black.opacity(0.1), radius: 10, y: 4)
        )
    }

    private func section<Content: View>(title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title)
                .appFont(14, .bold)
                .foregroundStyle(AppColor.titleDark)
            VStack(spacing: 10) {
                content()
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
            .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(sectionBg))
        }
    }
}

private struct KeyValueRow: View {
    let label: String
    let value: String
    var bold = false

    var body: some View {
        HStack {
            Text(label)
                .appFont(14, bold ? .bold : .regular)
                .foregroundStyle(bold ? AppColor.titleDark : AppColor.textSecondary)
                .lineLimit(2)
            Spacer()
            Text(value)
                .appFont(14, bold ? .bold : .regular)
                .foregroundStyle(AppColor.titleDark)
        }
        .accessibilityElement(children: .combine)
    }
}

/// "303 kcal", or a dash when the value is unknown rather than really zero.
func kcalText(_ kcal: Double, known: Bool) -> String {
    known ? "\(Int(kcal.rounded()).formatted(.number)) kcal" : "—"
}

func gramsText(_ grams: Double?) -> String {
    grams.map { "\(formatNumber($0))g" } ?? "—"
}

/// "300" for whole numbers, else one decimal ("50.6").
func formatNumber(_ value: Double) -> String {
    value.truncatingRemainder(dividingBy: 1) == 0 ? String(Int(value)) : String(format: "%.1f", value)
}

/// The server joins its labels with ";" ("Approximate; Light"): show them as "Approximate · Light".
private func displayTag(_ raw: String?) -> String? {
    let parts = (raw ?? "").split(separator: ";").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
    return parts.isEmpty ? nil : parts.joined(separator: " · ")
}
