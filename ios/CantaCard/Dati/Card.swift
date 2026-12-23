import Foundation

/// Formati di codice. I nomi sono quelli dell'app Android (e di ZXing), salvati nei file: non rinominarli.
enum CodeFormat: String, CaseIterable, Identifiable {
    case EAN_13, EAN_8, UPC_A, UPC_E, CODE_128, CODE_39, CODE_93, CODABAR, ITF
    case QR_CODE, DATA_MATRIX, AZTEC, PDF_417

    var id: String { rawValue }

    var label: String {
        switch self {
        case .EAN_13: "EAN-13"
        case .EAN_8: "EAN-8"
        case .UPC_A: "UPC-A"
        case .UPC_E: "UPC-E"
        case .CODE_128: "Code 128"
        case .CODE_39: "Code 39"
        case .CODE_93: "Code 93"
        case .CODABAR: "Codabar"
        case .ITF: "ITF"
        case .QR_CODE: "QR Code"
        case .DATA_MATRIX: "Data Matrix"
        case .AZTEC: "Aztec"
        case .PDF_417: "PDF417"
        }
    }
}

/// Luogo in cui la tessera è stata aperta (tessere vicine), arrotondato a circa 50 m.
struct CardPlace: Equatable {
    var lat: Double
    var lon: Double
    /// Giorni diversi in cui è stata aperta qui.
    var visits = 1
    /// Ultimo giorno, contato dal 1970.
    var lastDay: Int64 = 0
    /// "Non mostrarla qui".
    var hidden = false
}

/// Una tessera, con gli stessi campi di `Card.kt`. Gli orari sono millisecondi dal 1970.
struct Card: Identifiable, Equatable {
    var id = UUID().uuidString.lowercased()
    var name: String
    var number: String
    /// Resta una stringa per conservare formati sconosciuti a questa versione.
    var formatName: String
    /// ARGB.
    var color: UInt32
    var storeId: String?
    var image: String?
    var favorite = false
    var lastUsed: Int64 = 0
    var useCount = 0
    var createdAt: Int64 = 0
    var note: String?
    var updatedAt: Int64 = 0
    var backImage: String?
    /// `yyyy-MM-dd`.
    var expiry: String?
    var labels: [String] = []
    var archived = false
    var rank: Double?
    var places: [CardPlace] = []
    var placesReset: Int64 = 0
    var siteIcon = false
    var trashedAt: Int64 = 0

    static let trashDays: Int64 = 30
    static let trashMs: Int64 = trashDays * 24 * 60 * 60 * 1000

    var format: CodeFormat? { CodeFormat(rawValue: formatName) }
    var trashed: Bool { trashedAt > 0 }
    var expiryDate: Date? { Self.parseDate(expiry) }
    var initial: String { Self.initial(of: name) }
    var imageFiles: [String] { [image, backImage].compactMap { $0 } }

    /// Giorni che mancano alla scadenza (0 = oggi, negativo = scaduta).
    func daysToExpiry(today: Date = .now) -> Int? {
        guard let date = expiryDate else { return nil }
        let calendar = Calendar(identifier: .gregorian)
        return calendar.dateComponents([.day], from: calendar.startOfDay(for: today), to: date).day
    }

    static func now() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    static func initial(of name: String) -> String {
        name.first { $0.isLetter || $0.isNumber }.map { String($0).uppercased() } ?? "?"
    }

    static func parseDate(_ text: String?) -> Date? {
        guard let text, text.wholeMatch(of: /\d{4}-\d{2}-\d{2}/) != nil else { return nil }
        let parts = text.split(separator: "-").compactMap { Int($0) }
        let calendar = Calendar(identifier: .gregorian)
        let components = DateComponents(calendar: calendar, year: parts[0], month: parts[1], day: parts[2])
        return components.isValidDate ? components.date : nil
    }

    static func formatDate(_ date: Date) -> String {
        let c = Calendar(identifier: .gregorian).dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", c.year!, c.month!, c.day!)
    }

    /// Spazi in più tolti, vuote e doppioni (senza distinguere maiuscole) scartati.
    static func cleanLabels(_ labels: [String]) -> [String] {
        var seen = Set<String>()
        return labels
            .map { String($0.split(whereSeparator: \.isWhitespace).joined(separator: " ").prefix(30)) }
            .filter { !$0.isEmpty && seen.insert($0.lowercased()).inserted }
    }
}

/// Tessere più quelle cancellate (id → ora), che servono alla sincronizzazione dell'app Android.
struct CardSnapshot: Equatable {
    var cards: [Card] = []
    var deleted: [String: Int64] = [:]
}
