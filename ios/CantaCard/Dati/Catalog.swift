import Foundation

/// Negozio di `catalog/stores.json` (lo stesso file dell'app Android).
struct Store: Identifiable, Equatable {
    var id: String
    var name: String
    var aliases: [String] = []
    var color: UInt32?
    var formatName: String?
    var formerColors: [UInt32] = []
    /// Tessera che non è di un negozio (sanitaria, biblioteca...).
    var generic = false

    var format: CodeFormat? { formatName.flatMap(CodeFormat.init) }
}

struct Catalog {
    var version: Int
    var stores: [Store]

    static let bundled: Catalog = {
        guard let url = Bundle.main.url(forResource: "stores", withExtension: "json"),
              let data = try? Data(contentsOf: url), let catalog = try? decode(data) else {
            return Catalog(version: 0, stores: [])
        }
        return catalog
    }()

    func find(_ id: String?) -> Store? { id.flatMap { id in stores.first { $0.id == id } } }

    static func decode(_ data: Data) throws -> Catalog {
        let root = try CardJson.object(data)
        var seen = Set<String>()
        let stores = root.objects("stores").compactMap { item -> Store? in
            guard let o = item, let id = o.text("id"), let name = o.text("name"), seen.insert(id).inserted else { return nil }
            return Store(id: id, name: name, aliases: o["aliases"] as? [String] ?? [],
                         color: CardColors.parse(o.text("color")), formatName: o.text("format"),
                         formerColors: (o["formerColors"] as? [String] ?? []).compactMap(CardColors.parse),
                         generic: o.flag("generic"))
        }
        return Catalog(version: Int(root.number("version")), stores: stores)
    }

    /// Cerca in nome e alias: prima chi inizia con il testo, poi chi lo contiene.
    func search(_ query: String) -> [Store] {
        let q = Self.key(query)
        let sorted = stores.sorted { CardQuery.before($0.name, $1.name) }
        if q.isEmpty { return sorted }
        let ranked = sorted.map { store in
            (store, ([store.name] + store.aliases).map(Self.key).map { $0.hasPrefix(q) ? 0 : $0.contains(q) ? 1 : 2 }.min()!)
        }
        return ranked.filter { $0.1 == 0 }.map(\.0) + ranked.filter { $0.1 == 1 }.map(\.0)
    }

    /// Solo lettere e cifre senza accenti; "&" vale come "e".
    static func key(_ text: String) -> String {
        CardQuery.normalize(text.replacingOccurrences(of: "&", with: "e")).filter { $0.isLetter || $0.isNumber }
    }
}
