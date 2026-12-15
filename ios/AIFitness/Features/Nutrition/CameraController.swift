import AVFoundation
import SwiftUI
import UIKit

/// The back camera for food photos: a live preview and one-shot captures.
final class CameraController: NSObject, AVCapturePhotoCaptureDelegate {
    let session = AVCaptureSession()
    private let output = AVCapturePhotoOutput()
    private let queue = DispatchQueue(label: "food-scan.camera")
    private var configured = false
    private var pending: CheckedContinuation<Data, Error>?

    enum Access {
        case granted, denied, undetermined
    }

    static var access: Access {
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized: return .granted
        case .notDetermined: return .undetermined
        default: return .denied
        }
    }

    static func requestAccess() async -> Bool {
        await AVCaptureDevice.requestAccess(for: .video)
    }

    /// Sets up and starts the camera. False when there is no usable camera (e.g. the simulator).
    func start() async -> Bool {
        await withCheckedContinuation { continuation in
            queue.async {
                if !self.configured {
                    self.configured = self.configure()
                }
                if self.configured && !self.session.isRunning {
                    self.session.startRunning()
                }
                continuation.resume(returning: self.configured)
            }
        }
    }

    func stop() {
        queue.async {
            if self.session.isRunning { self.session.stopRunning() }
        }
    }

    /// Takes a photo and returns its file data (HEIC or JPEG).
    func capture() async throws -> Data {
        try await withCheckedThrowingContinuation { continuation in
            queue.async {
                guard self.pending == nil, self.session.isRunning else {
                    continuation.resume(throwing: CameraError.notReady)
                    return
                }
                self.pending = continuation
                self.output.capturePhoto(with: AVCapturePhotoSettings(), delegate: self)
            }
        }
    }

    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        queue.async {
            let continuation = self.pending
            self.pending = nil
            if let error {
                continuation?.resume(throwing: error)
            } else if let data = photo.fileDataRepresentation() {
                continuation?.resume(returning: data)
            } else {
                continuation?.resume(throwing: CameraError.noData)
            }
        }
    }

    private func configure() -> Bool {
        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
              let input = try? AVCaptureDeviceInput(device: device) else { return false }
        session.beginConfiguration()
        session.sessionPreset = .photo
        guard session.canAddInput(input), session.canAddOutput(output) else {
            session.commitConfiguration()
            return false
        }
        session.addInput(input)
        session.addOutput(output)
        session.commitConfiguration()
        return true
    }

    enum CameraError: LocalizedError {
        case notReady, noData

        var errorDescription: String? {
            switch self {
            case .notReady: return "The camera isn't ready yet."
            case .noData: return "Could not analyze this image. Try again."
            }
        }
    }
}

/// The live camera picture, filling its frame.
struct CameraPreview: UIViewRepresentable {
    let session: AVCaptureSession

    func makeUIView(context: Context) -> PreviewView {
        let view = PreviewView()
        view.previewLayer?.session = session
        view.previewLayer?.videoGravity = .resizeAspectFill
        return view
    }

    func updateUIView(_ view: PreviewView, context: Context) {}

    final class PreviewView: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var previewLayer: AVCaptureVideoPreviewLayer? { layer as? AVCaptureVideoPreviewLayer }
    }
}
