import Foundation

/// Regole dei luoghi imparati, come `LearnedPlaces.kt`.
enum LearnedPlaces {
    static let maxPlaces = 6
    private static let maxAgeDays: Int64 = 400
    /// Una tessera aperta per caso a casa resta lì una volta sola; al negozio si torna.
    private static let minVisits = 2

    /// Il giorno di oggi nel fuso del telefono, contato dal 1970.
    static func today(_ date: Date = .now) -> Int64 {
        Int64(((date.timeIntervalSince1970 + Double(TimeZone.current.secondsFromGMT(for: date))) / 86_400).rounded(.down))
    }

    /// Metri, con un'approssimazione che basta per poche centinaia di metri.
    static func distance(_ lat1: Double, _ lon1: Double, _ lat2: Double, _ lon2: Double) -> Double {
        let x = (lon2 - lon1) * cos((lat1 + lat2) / 2 * .pi / 180) * 111_320
        let y = (lat2 - lat1) * 110_574
        return (x * x + y * y).squareRoot()
    }

    /// Sulla griglia di 0,0005°, con quattro decimali.
    static func snap(_ value: Double) -> Double { ((value / 0.0005).rounded() * 5).rounded() / 10_000 }

    /// Annota un'apertura: al massimo una visita al giorno per luogo. `nil` se non cambia niente.
    static func record(_ places: [CardPlace], _ lat: Double, _ lon: Double, today: Int64) -> [CardPlace]? {
        var next = places.filter { today - $0.lastDay <= maxAgeDays }
        let near = next.indices
            .map { (index: $0, distance: distance(next[$0].lat, next[$0].lon, lat, lon)) }
            .min { $0.distance < $1.distance }
        if let near, near.distance <= 100 {
            if next[near.index].lastDay < today {
                next[near.index].lastDay = today
                // Un luogo nascosto non si reimpara.
                if !next[near.index].hidden { next[near.index].visits += 1 }
            }
        } else {
            next.append(CardPlace(lat: snap(lat), lon: snap(lon), visits: 1, lastDay: today))
        }
        next = tidy(next)
        return next == places ? nil : next
    }

    /// "Non mostrarla qui". `nil` se non c'è nessun luogo da nascondere.
    static func hide(_ places: [CardPlace], _ lat: Double, _ lon: Double, radius: Double, today: Int64) -> [CardPlace]? {
        var next = places
        for i in next.indices where !next[i].hidden && distance(next[i].lat, next[i].lon, lat, lon) <= radius {
            next[i].hidden = true
            next[i].lastDay = max(next[i].lastDay, today)
        }
        return next == places ? nil : tidy(next)
    }

    /// Metri dal luogo più vicino tra quelli visti in almeno due giorni.
    static func nearest(_ places: [CardPlace], _ lat: Double, _ lon: Double, _ today: Int64) -> Double? {
        places.filter { !$0.hidden && $0.visits >= minVisits && today - $0.lastDay <= maxAgeDays }
            .map { distance($0.lat, $0.lon, lat, lon) }.min()
    }

    /// Restano i nascosti, poi i più frequentati, in ordine fisso.
    private static func tidy(_ places: [CardPlace]) -> [CardPlace] {
        var kept = places
        if kept.count > maxPlaces {
            kept.sort { ($0.hidden ? 1 : 0, $0.visits, $0.lastDay) > ($1.hidden ? 1 : 0, $1.visits, $1.lastDay) }
            kept = Array(kept.prefix(maxPlaces))
        }
        return kept.sorted { ($0.lat, $0.lon) < ($1.lat, $1.lon) }
    }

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
        return tidy(merged)
    }
}
