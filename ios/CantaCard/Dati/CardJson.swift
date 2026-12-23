import Foundation

typealias JSONObject = [String: Any]

enum DataError: Error { case notJson, notABackup }

/// Lettura tollerante, come `org.json` nell'app Android.
extension Dictionary where Key == String, Value == Any {
    /// Stringa non vuota o `nil`.
    func text(_ key: String) -> String? {
        if let s = self[key] as? String { return s.isEmpty ? nil : s }
        return (self[key] as? NSNumber)?.stringValue
    }

    func number(_ key: String) -> Int64 {
        if let n = self[key] as? NSNumber { return n.int64Value }
        return Int64(self[key] as? String ?? "") ?? 0
    }

    func decimal(_ key: String) -> Double? {
        let value = (self[key] as? NSNumber)?.doubleValue ?? Double(self[key] as? String ?? "")
        return value?.isFinite == true ? value : nil
    }

    func flag(_ key: String) -> Bool { (self[key] as? NSNumber)?.boolValue ?? false }

    func objects(_ key: String) -> [JSONObject?] { (self[key] as? [Any] ?? []).map { $0 as? JSONObject } }
}

/// Le tessere in JSON: stesso schema di `CardJson.kt`, usato sia in `cards.json` sia nei backup.
enum CardJson {
    static let version = 1

    struct Decoded {
        var cards: [Card]
        /// Record scartati perché illeggibili o ripetuti.
        var skipped: Int
        var deleted: [String: Int64]
    }

    static func object(_ data: Data) throws -> JSONObject {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? JSONObject else { throw DataError.notJson }
        return root
    }

    static func encode(_ snapshot: CardSnapshot) throws -> Data {
        var root: JSONObject = ["version": version, "cards": snapshot.cards.map(toJson)]
        putDeleted(&root, snapshot.deleted)
        return try JSONSerialization.data(withJSONObject: root)
    }

    static func putDeleted(_ root: inout JSONObject, _ deleted: [String: Int64]) {
        if !deleted.isEmpty { root["deleted"] = deleted.map { ["id": $0.key, "at": $0.value] as JSONObject } }
    }

    static func decode(_ root: JSONObject) -> Decoded {
        var seen = Set<String>()
        var result = Decoded(cards: [], skipped: 0, deleted: [:])
        for item in root.objects("cards") {
            if let card = item.flatMap(fromJson), seen.insert(card.id).inserted {
                result.cards.append(card)
            } else {
                result.skipped += 1
            }
        }
        for case let item? in root.objects("deleted") {
            guard let id = item.text("id"), item.number("at") > 0 else { continue }
            result.deleted[id] = max(item.number("at"), result.deleted[id] ?? 0)
        }
        return result
    }

    static func toJson(_ card: Card) -> JSONObject {
        var o: JSONObject = [
            "id": card.id, "name": card.name, "number": card.number, "format": card.formatName,
            "color": CardColors.toHex(card.color), "favorite": card.favorite, "lastUsed": card.lastUsed,
            "useCount": card.useCount, "createdAt": card.createdAt,
        ]
        o["storeId"] = card.storeId
        o["image"] = card.image
        o["note"] = card.note
        o["backImage"] = card.backImage
        o["expiry"] = card.expiry
        o["rank"] = card.rank
        if card.updatedAt > 0 { o["updatedAt"] = card.updatedAt }
        if !card.labels.isEmpty { o["labels"] = card.labels }
        if card.archived { o["archived"] = true }
        if !card.places.isEmpty {
            o["places"] = card.places.map { p -> JSONObject in
                var place: JSONObject = ["lat": p.lat, "lon": p.lon, "n": p.visits, "day": p.lastDay]
                if p.hidden { place["hidden"] = true }
                return place
            }
        }
        if card.placesReset > 0 { o["placesReset"] = card.placesReset }
        if card.siteIcon { o["siteIcon"] = true }
        if card.trashedAt > 0 { o["trashedAt"] = card.trashedAt }
        return o
    }

    /// `nil` se mancano id, numero o formato.
    static func fromJson(_ o: JSONObject) -> Card? {
        guard let id = o.text("id"), let number = o.text("number"), let format = o.text("format") else { return nil }
        let name = o.text("name") ?? ""
        var card = Card(id: id, name: name, number: number, formatName: format,
                        color: CardColors.parse(o.text("color")) ?? CardColors.forName(name))
        card.storeId = o.text("storeId")
        card.image = o.text("image")
        card.favorite = o.flag("favorite")
        card.lastUsed = max(0, o.number("lastUsed"))
        card.useCount = Int(max(0, o.number("useCount")))
        card.createdAt = max(0, o.number("createdAt"))
        card.note = o.text("note")
        card.updatedAt = max(0, o.number("updatedAt"))
        card.backImage = o.text("backImage")
        card.expiry = o.text("expiry").flatMap { Card.parseDate($0) == nil ? nil : $0 }
        card.labels = Array(Card.cleanLabels((o["labels"] as? [Any] ?? []).compactMap { $0 as? String }).prefix(50))
        card.archived = o.flag("archived")
        card.rank = o.decimal("rank")
        card.places = Array(o.objects("places").compactMap(place).prefix(20))
        card.placesReset = max(0, o.number("placesReset"))
        card.siteIcon = o.flag("siteIcon")
        card.trashedAt = max(0, o.number("trashedAt"))
        return card
    }

    private static func place(_ o: JSONObject?) -> CardPlace? {
        guard let o, let lat = o.decimal("lat"), let lon = o.decimal("lon"),
              (-90...90).contains(lat), (-180...180).contains(lon) else { return nil }
        return CardPlace(lat: lat, lon: lon, visits: max(1, Int(o.number("n"))),
                         lastDay: max(0, o.number("day")), hidden: o.flag("hidden"))
    }
}
