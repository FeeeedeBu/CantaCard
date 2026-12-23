import CoreGraphics
import Foundation

/// Colore principale di un logo, con lo stesso calcolo di `IconColors.kt`: vince la tinta che copre più
/// superficie, senza contare bianco, nero e grigio. Se il colore del catalogo è ben presente vince lui.
enum IconColors {
    private static let bins = 24

    static func dominant(_ image: CGImage, preferred: UInt32? = nil) -> UInt32? {
        guard let bitmap = PixelBuffer(image) else { return nil }
        let step = max(1, max(bitmap.width, bitmap.height) / 64)
        var pixels: [UInt32] = []
        for y in stride(from: 0, to: bitmap.height, by: step) {
            for x in stride(from: 0, to: bitmap.width, by: step) { pixels.append(bitmap.argb(x, y)) }
        }
        return dominant(pixels, preferred: preferred)
    }

    /// Pixel ARGB non premoltiplicati.
    static func dominant(_ pixels: [UInt32], preferred: UInt32? = nil) -> UInt32? {
        var weight = [Double](repeating: 0, count: bins)
        var opaque = 0
        var colored: [(color: UInt32, bin: Int, saturation: Double)] = []
        for p in pixels where p >> 24 >= 128 {
            opaque += 1
            guard let hue = hue(p) else { continue }
            colored.append((p, hue.bin, hue.saturation))
            weight[hue.bin] += hue.saturation
        }
        if opaque == 0 || Double(colored.count) < Double(opaque) * 0.04 { return nil }
        // Tinta insieme alle due vicine: un colore a cavallo di due fasce non si divide.
        let around = (0..<bins).map { bin -> Double in
            let next = weight[(bin + 1) % bins]
            let previous = weight[(bin + bins - 1) % bins]
            return weight[bin] + 0.5 * (next + previous)
        }
        if let preferred, let hue = hue(preferred), hue.saturation >= 0.5, around[hue.bin] >= weight.reduce(0, +) * 0.2 {
            return preferred
        }
        let best = around.firstIndex(of: around.max()!)!
        var r = 0.0, g = 0.0, b = 0.0, total = 0.0
        for p in colored {
            let distance = abs(p.bin - best)
            if min(distance, bins - distance) > 1 { continue }
            // Al quadrato: i bordi sfumati verso il bianco non schiariscono il colore.
            let w = p.saturation * p.saturation
            r += Double(p.color >> 16 & 0xFF) * w
            g += Double(p.color >> 8 & 0xFF) * w
            b += Double(p.color & 0xFF) * w
            total += w
        }
        if total <= 0 { return nil }
        let red = UInt32((r / total).rounded()), green = UInt32((g / total).rounded()), blue = UInt32((b / total).rounded())
        return 0xFF000000 | red << 16 | green << 8 | blue
    }

    private static func hue(_ p: UInt32) -> (bin: Int, saturation: Double)? {
        let r = Double(p >> 16 & 0xFF), g = Double(p >> 8 & 0xFF), b = Double(p & 0xFF)
        let high = max(r, g, b), delta = high - min(r, g, b)
        if high < 48 || delta / high < 0.28 { return nil }
        var hue: Double
        if high == r { hue = (g - b) / delta } else if high == g { hue = (b - r) / delta + 2 } else { hue = (r - g) / delta + 4 }
        if hue < 0 { hue += 6 }
        return (min(bins - 1, Int(hue / 6 * Double(bins))), delta / high)
    }
}

/// I pixel di un'immagine in RGBA.
struct PixelBuffer {
    let width: Int
    let height: Int
    private let bytes: [UInt8]

    init?(_ image: CGImage) {
        width = image.width
        height = image.height
        guard width > 0, height > 0 else { return nil }
        var data = [UInt8](repeating: 0, count: width * height * 4)
        let drawn = data.withUnsafeMutableBytes { raw -> Bool in
            guard let context = Images.context(image.width, image.height, data: raw.baseAddress) else { return false }
            context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
            return true
        }
        guard drawn else { return nil }
        bytes = data
    }

    func alpha(_ x: Int, _ y: Int) -> UInt8 { bytes[(y * width + x) * 4 + 3] }

    func argb(_ x: Int, _ y: Int) -> UInt32 {
        let i = (y * width + x) * 4
        let a = UInt32(bytes[i + 3])
        if a == 0 { return 0 }
        // Nel bitmap i colori sono premoltiplicati per la trasparenza.
        let part = { (k: Int) -> UInt32 in min(255, UInt32(bytes[i + k]) * 255 / a) }
        return a << 24 | part(0) << 16 | part(1) << 8 | part(2)
    }
}
