import UIKit
import ImageIO

/// Photos taken or picked for a food scan are shrunk before upload: a phone photo is often
/// 3-10 MB, while the analyzer needs far less. They stay in memory and are never saved.
enum FoodPhotos {
    /// Longest side of the uploaded image, in pixels.
    static let maxUploadSide = 1280
    static let jpegQuality: CGFloat = 0.85

    /// An upright JPEG at most `maxUploadSide` pixels on its longest side, and the picture to
    /// show while it is analyzed. Nil when `data` isn't an image.
    static func prepareUpload(_ data: Data) -> (jpeg: Data, preview: UIImage)? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            // Applies the EXIF orientation, so camera photos aren't sideways.
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceThumbnailMaxPixelSize: maxUploadSide,
        ]
        guard let cgImage = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) else { return nil }
        let image = UIImage(cgImage: cgImage)
        guard let jpeg = image.jpegData(compressionQuality: jpegQuality) else { return nil }
        return (jpeg, image)
    }
}
