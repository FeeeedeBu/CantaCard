import UIKit
import XCTest
@testable import CantaCard

final class BarcodeTests: XCTestCase {
    private let samples: [(CodeFormat, String)] = [
        (.EAN_13, "8001234567897"), (.EAN_13, "0412345678903"), (.EAN_8, "96385074"), (.UPC_A, "036000291452"),
        (.UPC_E, "01234565"), (.CODE_128, "CARD-0042-xy"), (.CODE_128, "2601234567890"), (.CODE_128, "AB123456789"),
        (.CODE_39, "ABC12345"), (.CODE_93, "ABC12345"), (.CODE_93, "Ab/c+1"), (.CODABAR, "A123456B"), (.ITF, "12345678"),
        (.QR_CODE, "https://example.com/tessera/123"), (.QR_CODE, "Tessera Caffè ☕"), (.DATA_MATRIX, "123456789"),
        (.DATA_MATRIX, "Tessera 0042 / caffè"), (.DATA_MATRIX, String(repeating: "Prova 12 ", count: 12)),
        (.AZTEC, "123456789"), (.PDF_417, "123456789"),
    ]

    func testCode128Table() {
        XCTAssertEqual(LinearCodes.code128Widths.count, 107)
        XCTAssertEqual(Set(LinearCodes.code128Widths).count, 107)
        XCTAssertTrue(LinearCodes.code128Widths.dropLast().allSatisfy { $0.compactMap(\.wholeNumberValue).reduce(0, +) == 11 })
    }

    func testEan13() {
        let code = BarcodeEncoder.encode("4006381333931", .EAN_13)
        XCTAssertEqual(code?.width, 95)
        XCTAssertEqual(code?.isLinear, true)
        XCTAssertEqual(code, BarcodeEncoder.encode("400638133393", .EAN_13), "la cifra di controllo si aggiunge da sola")
    }

    func testInvalidContent() {
        XCTAssertNil(BarcodeEncoder.encode("4006381333932", .EAN_13))
        XCTAssertNil(BarcodeEncoder.encode("ABC", .EAN_13))
        XCTAssertNil(BarcodeEncoder.encode("123", .EAN_8))
        XCTAssertNil(BarcodeEncoder.encode("123", .ITF))
        XCTAssertNil(BarcodeEncoder.encode("", .QR_CODE))
    }

    /// Ogni codice si disegna e, dove il simulatore sa leggerlo, si rilegge uguale. Con
    /// CARTELLA_CODICI le immagini restano su disco, per controllarle anche con ZXing.
    func testEveryFormatIsReadable() throws {
        XCTAssertEqual(Set(samples.map(\.0)), Set(CodeFormat.allCases))
        let folder = ProcessInfo.processInfo.environment["CARTELLA_CODICI"].map { URL(fileURLWithPath: $0) }
        var expected: [[String: String]] = []
        for (i, (format, text)) in samples.enumerated() {
            let matrix = try XCTUnwrap(BarcodeEncoder.encode(text, format), "\(format) non generato")
            let image = render(matrix)
            if let folder {
                try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
                try image.pngData()?.write(to: folder.appendingPathComponent("\(i).png"))
                expected.append(["file": "\(i).png", "format": format.rawValue, "text": text])
            }
            if let read = PhotoReader.read(image), format == .EAN_13 || format == .CODE_128 || format == .QR_CODE {
                XCTAssertEqual(read.text, text)
                XCTAssertEqual(read.format, format)
            }
        }
        if let folder {
            try JSONSerialization.data(withJSONObject: expected).write(to: folder.appendingPathComponent("attesi.json"))
        }
    }

    private func render(_ matrix: BarcodeMatrix) -> UIImage {
        let size = CGSize(width: 1000, height: matrix.isLinear ? 500 : 1000)
        let layout = BarcodeLayout(matrix, max: size)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        return UIGraphicsImageRenderer(size: size, format: format).image { context in
            UIColor.white.setFill()
            context.fill(CGRect(origin: .zero, size: size))
            UIColor.black.setFill()
            let x = ((size.width - layout.codeSize.width) / 2).rounded(), y = ((size.height - layout.codeSize.height) / 2).rounded()
            for bar in layout.bars(matrix) { context.fill(bar.offsetBy(dx: x, dy: y)) }
        }
    }
}
