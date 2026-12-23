import ImageIO
import UIKit
import UniformTypeIdentifiers

/// Lettura e riduzione dei loghi, come `Bitmaps.kt`.
enum Images {
    static let iconSide = 256

    /// Un'immagine più larga che alta è la foto di una tessera, non un'icona.
    static func isPhoto(_ width: Int, _ height: Int) -> Bool { height > 0 && Double(width) / Double(height) > 1.3 }

    static func context(_ width: Int, _ height: Int, data: UnsafeMutableRawPointer? = nil) -> CGContext? {
        CGContext(data: data, width: width, height: height, bitsPerComponent: 8, bytesPerRow: width * 4,
                  space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)
    }

    /// Al massimo 1024 px di lato; in un `.ico` con più misure vale la più grande.
    static func decode(_ data: Data) -> CGImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
        var best: (index: Int, side: Int)?
        for i in 0..<min(CGImageSourceGetCount(source), 32) {
            guard let info = CGImageSourceCopyPropertiesAtIndex(source, i, nil) as? [CFString: Any],
                  let w = info[kCGImagePropertyPixelWidth] as? Int, let h = info[kCGImagePropertyPixelHeight] as? Int,
                  w > 0, h > 0, w <= 8192, h <= 8192 else { continue }
            if max(w, h) > best?.side ?? 0 { best = (i, max(w, h)) }
        }
        guard let best else { return nil }
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceThumbnailMaxPixelSize: min(best.side, 1024),
            kCGImageSourceCreateThumbnailWithTransform: true,
        ]
        return CGImageSourceCreateThumbnailAtIndex(source, best.index, options as CFDictionary)
    }

    static func png(_ image: CGImage) -> Data? {
        let data = NSMutableData()
        guard let target = CGImageDestinationCreateWithData(data, UTType.png.identifier as CFString, 1, nil) else { return nil }
        CGImageDestinationAddImage(target, image, nil)
        return CGImageDestinationFinalize(target) ? data as Data : nil
    }

    static func fit(_ image: CGImage, _ side: Int = iconSide) -> CGImage {
        let longest = max(image.width, image.height)
        return longest <= side ? image : scaled(image, Double(side) / Double(longest), smooth: true)
    }

    /// Ingrandisce di un fattore intero senza sfumare: una favicon da 16 px resta nitida.
    static func enlargeSharp(_ image: CGImage) -> CGImage {
        let factor = 128 / max(image.width, image.height)
        return factor <= 1 ? image : scaled(image, Double(factor), smooth: false)
    }

    private static func scaled(_ image: CGImage, _ ratio: Double, smooth: Bool) -> CGImage {
        let w = max(1, Int((Double(image.width) * ratio).rounded()))
        let h = max(1, Int((Double(image.height) * ratio).rounded()))
        guard let context = context(w, h) else { return image }
        context.interpolationQuality = smooth ? .high : .none
        context.draw(image, in: CGRect(x: 0, y: 0, width: w, height: h))
        return context.makeImage() ?? image
    }

    /// Toglie i bordi trasparenti e centra il logo su un quadrato: anche se è largo resta un'icona.
    static func squareLogo(_ image: CGImage) -> CGImage {
        let logo = trimmed(image)
        if logo.width == logo.height { return logo }
        let side = max(logo.width, logo.height)
        guard let context = context(side, side) else { return logo }
        context.draw(logo, in: CGRect(x: (side - logo.width) / 2, y: (side - logo.height) / 2, width: logo.width, height: logo.height))
        return context.makeImage() ?? logo
    }

    private static func trimmed(_ image: CGImage) -> CGImage {
        guard let pixels = PixelBuffer(image) else { return image }
        var left = pixels.width, right = -1, top = pixels.height, bottom = -1
        for y in 0..<pixels.height {
            for x in 0..<pixels.width where pixels.alpha(x, y) > 8 {
                left = min(left, x)
                right = max(right, x)
                top = min(top, y)
                bottom = max(bottom, y)
            }
        }
        if right < 0 { return image }
        return image.cropping(to: CGRect(x: left, y: top, width: right - left + 1, height: bottom - top + 1)) ?? image
    }

    // MARK: Immagini delle tessere

    private static let cache = NSCache<NSString, UIImage>()

    /// I file delle immagini cambiano nome a ogni sostituzione: una copia in memoria resta sempre valida.
    static func load(_ url: URL?) -> UIImage? {
        guard let url else { return nil }
        if let image = cache.object(forKey: url.path as NSString) { return image }
        guard let image = UIImage(contentsOfFile: url.path) else { return nil }
        cache.setObject(image, forKey: url.path as NSString)
        return image
    }
}
