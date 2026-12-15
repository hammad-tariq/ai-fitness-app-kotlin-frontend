import SwiftUI
import UIKit

/// An asset-catalog picture decoded at the size it is shown, not in full.
///
/// Some pictures are several thousand pixels wide (the `*_statue` pose pictures are
/// 3900 x 2912, about 45 MB each once decoded). The files stay as they are; this view only
/// decodes a smaller copy, like Coil does on Android.
struct AssetImage: View {
    let name: String
    /// Longest side of the decoded copy, in pixels.
    var maxPixelSize: CGFloat = 1200
    var contentMode: ContentMode = .fit

    @State private var image: UIImage?

    var body: some View {
        Group {
            // A copy decoded before shows at once; otherwise the last one until this loads.
            if let shown = AssetImageLoader.cached(name, maxPixelSize: maxPixelSize) ?? image {
                Image(uiImage: shown)
                    .resizable()
                    .aspectRatio(contentMode: contentMode)
            } else {
                Color.clear
            }
        }
        .task(id: name) {
            image = await AssetImageLoader.load(name, maxPixelSize: maxPixelSize)
        }
        .accessibilityHidden(true)
    }
}

enum AssetImageLoader {
    private static let cache: NSCache<NSString, UIImage> = {
        let cache = NSCache<NSString, UIImage>()
        cache.totalCostLimit = 80 * 1024 * 1024
        return cache
    }()

    /// Synchronous cache lookup, so a picture shown before appears without a flash.
    static func cached(_ name: String, maxPixelSize: CGFloat) -> UIImage? {
        cache.object(forKey: key(name, maxPixelSize))
    }

    static func load(_ name: String, maxPixelSize: CGFloat) async -> UIImage? {
        let key = key(name, maxPixelSize)
        if let hit = cache.object(forKey: key) { return hit }
        let image = await Task.detached(priority: .userInitiated) { () -> UIImage? in
            guard let full = UIImage(named: name) else { return nil }
            let pixelWidth = full.size.width * full.scale
            let pixelHeight = full.size.height * full.scale
            let longest = max(pixelWidth, pixelHeight)
            guard longest > maxPixelSize, longest > 0 else { return full }
            let factor = maxPixelSize / longest
            let target = CGSize(width: (pixelWidth * factor).rounded(), height: (pixelHeight * factor).rounded())
            return full.preparingThumbnail(of: target) ?? full
        }.value
        if let image {
            let cost = Int(image.size.width * image.scale * image.size.height * image.scale * 4)
            cache.setObject(image, forKey: key, cost: cost)
        }
        return image
    }

    private static func key(_ name: String, _ size: CGFloat) -> NSString {
        "\(name)@\(Int(size))" as NSString
    }
}
