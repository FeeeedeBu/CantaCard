import CoreImage
import CoreImage.CIFilterBuiltins
import UIKit

/// Codice con un elemento per modulo, senza margini. I codici a barre hanno una riga sola.
struct BarcodeMatrix: Equatable {
    var rows: [[Bool]]
    var width: Int { rows[0].count }
    var height: Int { rows.count }
    var isLinear: Bool { rows.count == 1 }
}

/// Disegna i codici: EAN, Code 39 e gli altri a barre e i Data Matrix li scriviamo noi, il resto lo fa Core Image.
enum BarcodeEncoder {
    /// `nil` se il contenuto non è valido per il formato (per esempio cifra di controllo EAN errata).
    static func encode(_ content: String, _ format: CodeFormat) -> BarcodeMatrix? {
        if content.isEmpty { return nil }
        switch format {
        case .EAN_13: return linear(LinearCodes.ean13(content))
        case .EAN_8: return linear(LinearCodes.ean8(content))
        case .UPC_A: return content.count == 11 || content.count == 12 ? linear(LinearCodes.ean13("0" + content)) : nil
        case .UPC_E: return linear(LinearCodes.upcE(content))
        case .CODE_128: return linear(LinearCodes.code128(content))
        case .CODE_39: return linear(LinearCodes.code39(content))
        case .CODE_93: return linear(LinearCodes.code93(content))
        case .CODABAR: return linear(LinearCodes.codabar(content))
        case .ITF: return linear(LinearCodes.itf(content))
        case .DATA_MATRIX: return DataMatrix.encode(content).map(BarcodeMatrix.init)
        case .QR_CODE:
            let filter = CIFilter.qrCodeGenerator()
            filter.message = message(content)
            filter.correctionLevel = "M"
            return matrix(filter.outputImage)
        case .AZTEC:
            let filter = CIFilter.aztecCodeGenerator()
            filter.message = message(content)
            return matrix(filter.outputImage)
        case .PDF_417:
            let filter = CIFilter.pdf417BarcodeGenerator()
            filter.message = message(content)
            return matrix(filter.outputImage)
        }
    }

    private static func linear(_ modules: [Bool]?) -> BarcodeMatrix? { modules.map { BarcodeMatrix(rows: [$0]) } }

    /// Latin-1 quando basta: i lettori vecchi in cassa non gestiscono sempre UTF-8.
    private static func message(_ text: String) -> Data { text.data(using: .isoLatin1) ?? Data(text.utf8) }

    /// Legge l'immagine di Core Image (un pixel per modulo) e toglie il margine bianco.
    private static func matrix(_ image: CIImage?) -> BarcodeMatrix? {
        guard let image else { return nil }
        let context = CIContext(options: [.useSoftwareRenderer: true])
        guard let cg = context.createCGImage(image, from: image.extent) else { return nil }
        let width = cg.width, height = cg.height
        var pixels = [UInt8](repeating: 255, count: width * height)
        let drawn = pixels.withUnsafeMutableBytes { buffer -> Bool in
            guard let canvas = CGContext(data: buffer.baseAddress, width: width, height: height, bitsPerComponent: 8,
                                         bytesPerRow: width, space: CGColorSpaceCreateDeviceGray(),
                                         bitmapInfo: CGImageAlphaInfo.none.rawValue) else { return false }
            canvas.interpolationQuality = .none
            canvas.draw(cg, in: CGRect(x: 0, y: 0, width: width, height: height))
            return true
        }
        guard drawn else { return nil }
        let rows = (0..<height).map { y in (0..<width).map { x in pixels[y * width + x] < 128 } }
        guard let top = rows.firstIndex(where: { $0.contains(true) }),
              let bottom = rows.lastIndex(where: { $0.contains(true) }),
              let left = rows.compactMap({ $0.firstIndex(of: true) }).min(),
              let right = rows.compactMap({ $0.lastIndex(of: true) }).max() else { return nil }
        return BarcodeMatrix(rows: rows[top...bottom].map { Array($0[left...right]) })
    }
}

/// Dimensioni a schermo in pixel, come `BarcodeLayout.kt`: scala intera, così le barre restano nitide.
struct BarcodeLayout {
    var scale: CGFloat
    var quiet: Int
    var codeSize: CGSize

    static let linearRatio: CGFloat = 0.4

    init(_ matrix: BarcodeMatrix, max size: CGSize) {
        quiet = matrix.isLinear ? 12 : 4
        let wide = CGFloat(matrix.width)
        let high = matrix.isLinear ? wide * Self.linearRatio : CGFloat(matrix.height)
        let margin = CGFloat(2 * quiet)
        let raw = min(size.width / (wide + margin), size.height / (high + margin))
        scale = raw >= 2 ? raw.rounded(.down) : max(0, raw)
        codeSize = CGSize(width: wide * scale, height: (high * scale).rounded(.down))
    }

    /// Rettangoli neri (in pixel) con l'origine nell'angolo del codice.
    func bars(_ matrix: BarcodeMatrix) -> [CGRect] {
        var rects: [CGRect] = []
        let rowHeight = matrix.isLinear ? codeSize.height : scale
        for (y, row) in matrix.rows.enumerated() {
            var x = 0
            while x < row.count {
                guard row[x] else { x += 1; continue }
                let start = x
                while x < row.count, row[x] { x += 1 }
                rects.append(CGRect(x: CGFloat(start) * scale, y: CGFloat(y) * rowHeight,
                                    width: CGFloat(x - start) * scale, height: rowHeight))
            }
        }
        return rects
    }
}
