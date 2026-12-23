import Foundation

/// Posizione del telefono, con la precisione in metri.
struct Fix: Equatable {
    var lat: Double
    var lon: Double
    var accuracy: Double
}

/// Punti vendita di `places/places.txt` (© contributori di OpenStreetMap, ODbL), come `StorePlaces.kt`:
/// una riga per negozio, `conad 45.46421 9.18951`.
struct StorePlaces {
    /// Data dei dati, yyyyMMdd.
    var version: Int
    var count: Int
    private var points: [String: [(lat: Double, lon: Double)]]
    /// Voci che si cercano per categoria di luoghi: la tessera sanitaria nelle farmacie.
    var keys: [String: String] = [:]

    init?(_ data: Data) {
        var lines = data.split(separator: 10).makeIterator()
        let mark = "# cantacard-places "
        guard let first = lines.next() else { return nil }
        let header = String(decoding: first, as: UTF8.self)
        guard header.hasPrefix(mark) else { return nil }
        let parts = header.dropFirst(mark.count).split(whereSeparator: \.isWhitespace)
        // Un formato più recente non si legge: resta la copia di prima.
        guard let format = parts.first.flatMap({ Int($0) }), format <= 1 else { return nil }
        version = parts.count > 1 ? Int(parts[1]) ?? 0 : 0
        var found: [String: [(lat: Double, lon: Double)]] = [:]
        var total = 0
        while let line = lines.next() {
            if line.first == 35 { continue }
            let fields = line.split(separator: 32)
            guard fields.count == 3, let lat = Self.decimal(fields[1]), let lon = Self.decimal(fields[2]),
                  abs(lat) <= 90, abs(lon) <= 180 else { continue }
            found[String(decoding: fields[0], as: UTF8.self), default: []].append((lat, lon))
            total += 1
        }
        points = found
        count = total
    }

    private static func decimal(_ bytes: Data) -> Double? {
        Double(String(decoding: bytes, as: UTF8.self).trimmingCharacters(in: .whitespaces))
    }

    /// Metri dal negozio più vicino della catena, `nil` se non ce n'è uno entro circa un chilometro.
    func nearest(_ storeId: String?, _ lat: Double, _ lon: Double) -> Double? {
        guard let storeId, let list = points[keys[storeId] ?? storeId] else { return nil }
        var best: Double?
        for p in list where abs(p.lat - lat) < 0.01 {
            let d = LearnedPlaces.distance(p.lat, p.lon, lat, lon)
            if d < best ?? 1_100 { best = d }
        }
        return best
    }
}

/// Quali tessere mostrare in "Qui vicino": stesse regole di `NearbyQuery.kt`.
enum NearbyQuery {
    static let limit = 8

    static func radius(_ fix: Fix) -> Double { min(300, max(150, fix.accuracy)) }

    /// La riga si rifà dopo 50 m o con una posizione più precisa, non per un GPS che oscilla.
    static func shouldUpdate(_ previous: Fix?, _ fix: Fix) -> Bool {
        guard let previous else { return true }
        return LearnedPlaces.distance(previous.lat, previous.lon, fix.lat, fix.lon) >= 50 || radius(fix) < radius(previous)
    }

    static func near(_ cards: [Card], _ fix: Fix, stores: StorePlaces?, today: Int64, learned: Bool) -> [String] {
        let radius = radius(fix)
        let found = cards.compactMap { card -> (card: Card, band: Int)? in
            if card.archived { return nil }
            let store = stores?.nearest(card.storeId, fix.lat, fix.lon) ?? .infinity
            let place = learned ? LearnedPlaces.nearest(card.places, fix.lat, fix.lon, today) ?? .infinity : .infinity
            let distance = min(store, place)
            // Entro 50 m contano uguali: è lo stesso centro commerciale.
            return distance <= radius ? (card, Int(distance) / 50) : nil
        }
        let sorted = found.sorted { a, b in
            if a.band != b.band { return a.band < b.band }
            if a.card.favorite != b.card.favorite { return a.card.favorite }
            return a.card.lastUsed > b.card.lastUsed
        }
        return sorted.prefix(limit).map(\.card.id)
    }

    /// Se no, è nella riga solo per un luogo imparato, che si può nascondere.
    static func nearStore(_ card: Card, _ fix: Fix, _ stores: StorePlaces?) -> Bool {
        (stores?.nearest(card.storeId, fix.lat, fix.lon) ?? .infinity) <= radius(fix)
    }

    /// Un luogo si impara solo se i punti vendita non spiegano già perché la tessera è stata aperta lì.
    static func shouldLearn(_ card: Card, _ fix: Fix, _ stores: StorePlaces?) -> Bool {
        (stores?.nearest(card.storeId, fix.lat, fix.lon) ?? .infinity) > 150
    }

    static func storesCanHelp(_ cards: [Card], _ catalog: Catalog) -> Bool {
        cards.contains { card in
            guard !card.archived, let store = catalog.find(card.storeId) else { return false }
            return !store.generic || store.placesKey != nil
        }
    }
}
