import Foundation

/// Contenuto del backup: stesso formato di `BackupFormat.kt`, i file passano da Android a iPhone e viceversa.
enum BackupFormat {
    static let formatVersion = 1
    static let jsonEntry = "cantacard.json"

    struct Content {
        var formatVersion: Int
        var cards: [Card]
        var skipped: Int
        var isNewer: Bool { formatVersion > BackupFormat.formatVersion }
    }

    static func imageEntry(_ id: String) -> String { "images/\(id).webp" }
    static func backImageEntry(_ id: String) -> String { "images/\(id)-back.webp" }

    static func isImageEntry(_ name: String) -> Bool {
        name.wholeMatch(of: /images\/[A-Za-z0-9-]{1,64}\.webp/) != nil
    }

    /// - Parameter entries: voci delle immagini presenti davvero nello zip.
    static func encode(_ cards: [Card], exportedAt: Int64, entries: Set<String>) throws -> Data {
        let list = cards.map { card -> JSONObject in
            var o = CardJson.toJson(card)
            let front = imageEntry(card.id), back = backImageEntry(card.id)
            o["image"] = card.image != nil && entries.contains(front) ? front : nil
            o["backImage"] = card.backImage != nil && entries.contains(back) ? back : nil
            return o
        }
        let root: JSONObject = ["formatVersion": formatVersion, "exportedAt": exportedAt, "cards": list]
        return try JSONSerialization.data(withJSONObject: root)
    }

    static func decode(_ data: Data) throws -> Content {
        let root = try CardJson.object(data)
        guard root["cards"] != nil else { throw DataError.notABackup }
        let decoded = CardJson.decode(root)
        let cards = decoded.cards.map { card -> Card in
            var card = card
            card.image = card.image.flatMap { isImageEntry($0) ? $0 : nil }
            card.backImage = card.backImage.flatMap { isImageEntry($0) ? $0 : nil }
            return card
        }
        let version = root["formatVersion"] == nil ? 1 : Int(root.number("formatVersion"))
        return Content(formatVersion: version, cards: cards, skipped: decoded.skipped)
    }
}

enum RestoreMode { case add, replace }

/// Regole del ripristino, uguali a `BackupMerge` dell'app Android.
enum BackupMerge {
    struct Result {
        var snapshot: CardSnapshot
        var added = 0
        var updated = 0
        var duplicates = 0
    }

    static func apply(_ current: CardSnapshot, incoming: [Card], mode: RestoreMode, now: Int64) -> Result {
        let trashed = current.cards.filter(\.trashed)
        let trashedIds = Set(trashed.map(\.id))
        var result = merge(current.cards.filter { !$0.trashed }, incoming, mode)
        let ids = Set(result.snapshot.cards.map(\.id))
        // Una tessera che era stata cancellata torna "modificata adesso": la sincronizzazione non la ricancella.
        var cards = result.snapshot.cards.map { card -> Card in
            guard current.deleted[card.id] != nil || trashedIds.contains(card.id) else { return card }
            var card = card
            card.updatedAt = max(card.updatedAt, now)
            return card
        }
        if mode == .add { cards += trashed.filter { !ids.contains($0.id) } }
        let kept = Set(cards.map(\.id))
        var deleted = current.deleted.filter { !ids.contains($0.key) }
        for card in current.cards where !kept.contains(card.id) { deleted[card.id] = now }
        result.snapshot = CardSnapshot(cards: cards, deleted: deleted)
        return result
    }

    private static func merge(_ current: [Card], _ incoming: [Card], _ mode: RestoreMode) -> Result {
        if mode == .replace { return Result(snapshot: CardSnapshot(cards: incoming), added: incoming.count) }
        var cards = current
        var index = Dictionary(uniqueKeysWithValues: current.enumerated().map { ($1.id, $0) })
        var codes = Set(current.map(codeKey))
        var result = Result(snapshot: CardSnapshot())
        for card in incoming {
            if let i = index[card.id] {
                let mine = cards[i]
                let places = LearnedPlaces.merge(mine.places, mine.placesReset, card.places, card.placesReset)
                if card.updatedAt > mine.updatedAt {
                    cards[i] = card
                    cards[i].lastUsed = max(card.lastUsed, mine.lastUsed)
                    cards[i].useCount = max(card.useCount, mine.useCount)
                    codes.insert(codeKey(card))
                    result.updated += 1
                } else {
                    result.duplicates += 1
                }
                cards[i].places = places
                cards[i].placesReset = max(mine.placesReset, card.placesReset)
            } else if codes.contains(codeKey(card)) {
                result.duplicates += 1
            } else {
                index[card.id] = cards.count
                cards.append(card)
                codes.insert(codeKey(card))
                result.added += 1
            }
        }
        result.snapshot.cards = cards
        return result
    }

    private static func codeKey(_ card: Card) -> String {
        card.formatName + "|" + card.number.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

/// Unione dei luoghi imparati, come `LearnedPlaces.merge` dell'app Android.
enum LearnedPlaces {
    static let maxPlaces = 6

    static func merge(_ a: [CardPlace], _ resetA: Int64, _ b: [CardPlace], _ resetB: Int64) -> [CardPlace] {
        if b.isEmpty && resetB <= resetA { return a }
        if a.isEmpty && resetA <= resetB { return b }
        let reset = max(resetA, resetB)
        var merged: [CardPlace] = []
        for place in a + b where place.lastDay >= reset {
            if let i = merged.firstIndex(where: { $0.lat == place.lat && $0.lon == place.lon }) {
                merged[i].visits = max(merged[i].visits, place.visits)
                merged[i].lastDay = max(merged[i].lastDay, place.lastDay)
                merged[i].hidden = merged[i].hidden || place.hidden
            } else {
                merged.append(place)
            }
        }
        if merged.count > maxPlaces {
            merged.sort { ($0.hidden ? 1 : 0, $0.visits, $0.lastDay) > ($1.hidden ? 1 : 0, $1.visits, $1.lastDay) }
            merged = Array(merged.prefix(maxPlaces))
        }
        return merged.sorted { ($0.lat, $0.lon) < ($1.lat, $1.lon) }
    }
}
