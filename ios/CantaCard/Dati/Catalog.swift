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
    var domain: String?
    /// Il logo sul sito del negozio, provato prima della ricerca automatica.
    var icon: URL?
    /// Categoria di luoghi di `places.txt` (farmacie, biblioteche) al posto dell'id.
    var placesKey: String?
    /// Disegno incluso nell'app, per le voci senza sito.
    var symbol: String?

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

    /// Letto fuori dal thread principale: aprire l'app non deve aspettare il catalogo.
    static func ready() async -> Catalog {
        await Task.detached(priority: .userInitiated) {
            _ = index
            return bundled
        }.value
    }

    /// Negozi in ordine alfabetico, con nome e alias già pronti per la ricerca.
    private static let index = makeIndex(bundled.stores)

    private static func makeIndex(_ stores: [Store]) -> [(store: Store, keys: [String])] {
        stores.sorted { CardQuery.before($0.name, $1.name) }.map { ($0, ([$0.name] + $0.aliases).map(key)) }
    }

    func find(_ id: String?) -> Store? { id.flatMap { id in stores.first { $0.id == id } } }

    static func decode(_ data: Data) throws -> Catalog {
        let root = try CardJson.object(data)
        var seen = Set<String>()
        let stores = root.objects("stores").compactMap { item -> Store? in
            guard let o = item, let id = o.text("id"), let name = o.text("name"), seen.insert(id).inserted else { return nil }
            let domain = o.text("domain")
            return Store(id: id, name: name, aliases: o["aliases"] as? [String] ?? [],
                         color: CardColors.parse(o.text("color")), formatName: o.text("format"),
                         formerColors: (o["formerColors"] as? [String] ?? []).compactMap(CardColors.parse),
                         generic: o.flag("generic"), domain: domain, icon: iconURL(o.text("icon"), domain),
                         placesKey: key(o, "places"), symbol: key(o, "symbol"))
        }
        return Catalog(version: Int(root.number("version")), stores: stores)
    }

    private static func key(_ o: JSONObject, _ name: String) -> String? {
        o.text(name).flatMap { $0.utf8.allSatisfy { (97...122).contains($0) || (48...57).contains($0) || $0 == 95 } ? $0 : nil }
    }

    /// Solo HTTPS e sul sito del negozio, mai immagini di servizi terzi.
    static func iconURL(_ text: String?, _ domain: String?) -> URL? {
        guard let domain, let url = text.flatMap({ URL(string: $0) }), url.scheme?.lowercased() == "https",
              let host = url.host()?.lowercased(), host == domain || host.hasSuffix("." + domain) else { return nil }
        return url
    }

    var placeKeys: [String: String] {
        Dictionary(uniqueKeysWithValues: stores.compactMap { store in store.placesKey.map { (store.id, $0) } })
    }

    /// Cerca in nome e alias del catalogo incluso: prima chi inizia con il testo, poi chi lo contiene.
    static func search(_ query: String) -> [Store] {
        let q = key(query)
        if q.isEmpty { return index.map(\.store) }
        let starts = index.filter { $0.keys.contains { $0.hasPrefix(q) } }.map(\.store)
        let ids = Set(starts.map(\.id))
        return starts + index.filter { item in !ids.contains(item.store.id) && item.keys.contains { $0.contains(q) } }.map(\.store)
    }

    /// Solo lettere e cifre senza accenti; "&" vale come "e".
    static func key(_ text: String) -> String {
        CardQuery.normalize(text.replacingOccurrences(of: "&", with: "e")).filter { $0.isLetter || $0.isNumber }
    }
}
