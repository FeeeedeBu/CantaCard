import Foundation

enum SortOrder: String, CaseIterable {
    case RECENT, NAME, MANUAL
}

/// Ordine, ricerca e doppioni: stesse regole di `CardQuery.kt`.
enum CardQuery {
    private static let italian = Locale(identifier: "it_IT")

    static func compare(_ a: String, _ b: String) -> ComparisonResult {
        a.compare(b, options: [.caseInsensitive, .diacriticInsensitive], locale: italian)
    }

    static func before(_ a: String, _ b: String) -> Bool { compare(a, b) == .orderedAscending }

    /// Preferite in cima, poi le altre, tutte e due nell'ordine scelto.
    static func sorted(_ cards: [Card], order: SortOrder = .RECENT) -> [Card] {
        cards.sorted { a, b in
            if a.favorite != b.favorite { return a.favorite }
            switch order {
            case .RECENT:
                return a.lastUsed != b.lastUsed ? a.lastUsed > b.lastUsed : before(a.name, b.name)
            case .NAME:
                let names = compare(a.name, b.name)
                return names == .orderedSame ? a.createdAt < b.createdAt : names == .orderedAscending
            case .MANUAL:
                if (a.rank == nil) != (b.rank == nil) { return a.rank != nil }
                if let x = a.rank, let y = b.rank, x != y { return x < y }
                return a.createdAt != b.createdAt ? a.createdAt < b.createdAt : before(a.name, b.name)
            }
        }
    }

    /// Per i widget: le preferite nel loro ordine, poi le altre per uso recente.
    static func quickAccess(_ cards: [Card], order: SortOrder) -> [Card] {
        let active = cards.filter { !$0.archived && !$0.trashed }
        return sorted(active.filter(\.favorite), order: order) + sorted(active.filter { !$0.favorite })
    }

    static func filter(_ cards: [Card], query: String) -> [Card] {
        let q = normalize(query.trimmingCharacters(in: .whitespacesAndNewlines))
        if q.isEmpty { return cards }
        let digits = q.replacingOccurrences(of: " ", with: "")
        return cards.filter { card in
            normalize(card.name).contains(q) || card.labels.contains { normalize($0).contains(q) } ||
                card.number.replacingOccurrences(of: " ", with: "").lowercased().contains(digits)
        }
    }

    static func labels(_ cards: [Card]) -> [String] {
        Card.cleanLabels(cards.flatMap(\.labels)).sorted(by: before)
    }

    /// Una tessera con lo stesso numero per lo stesso negozio (o con lo stesso nome, se senza negozio).
    static func findDuplicate(_ cards: [Card], number: String, format: CodeFormat?, storeId: String?,
                              name: String, excluding id: String?) -> Card? {
        let key = numberKey(number, format)
        if key.isEmpty { return nil }
        let cardName = normalize(name.trimmingCharacters(in: .whitespaces))
        return cards.first { card in
            guard card.id != id, numberKey(card.number, card.format) == key else { return false }
            if let storeId { return card.storeId == storeId }
            return card.storeId == nil && normalize(card.name.trimmingCharacters(in: .whitespaces)) == cardName
        }
    }

    /// Una UPC-A vale come l'EAN-13 con lo `0` davanti: le barre sono le stesse.
    static func numberKey(_ number: String, _ format: CodeFormat?) -> String {
        let compact = number.filter { !$0.isWhitespace }.lowercased()
        return format == .UPC_A && compact.count == 12 ? "0" + compact : compact
    }

    static func normalize(_ text: String) -> String {
        text.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "en_US_POSIX"))
    }
}

/// Regole per il numero scritto a mano, come `CardInput.kt`.
enum CardInput {
    private static let numeric: Set<CodeFormat> = [.EAN_13, .EAN_8, .UPC_A, .UPC_E, .ITF]

    static func normalize(_ raw: String, _ format: CodeFormat) -> String {
        numeric.contains(format) ? raw.filter { !$0.isWhitespace } : raw.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func guessFormat(_ number: String) -> CodeFormat {
        let compact = number.filter { !$0.isWhitespace }
        guard !compact.isEmpty, compact.allSatisfy({ $0.isASCII && $0.isNumber }) else { return .CODE_128 }
        return compact.count == 13 ? .EAN_13 : compact.count == 8 ? .EAN_8 : .CODE_128
    }
}
