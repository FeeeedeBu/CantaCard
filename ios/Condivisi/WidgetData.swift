import Foundation

/// Quello che serve ai widget di una tessera: mai il numero, che si vede solo aprendo l'app.
struct WidgetCard: Codable, Identifiable, Equatable {
    var id: String
    var name: String
    var color: UInt32
    var image: String?

    var url: URL { URL(string: "cantacard://card/\(id)") ?? URL(string: "cantacard://")! }
}

/// Cartella in comune tra app e widget (App Group): l'app ci scrive, i widget leggono.
enum SharedFolder {
    static let url: URL? = {
        // Chi rifirma l'app (Sideloadly, AltStore) può cambiare nome al gruppo: quello vero è nel profilo.
        let groups = profileGroups().sorted()
        let ordered = groups.filter { $0.contains("cantacard") } + groups + ["group.io.github.loller111.cantacard"]
        return ordered.lazy.compactMap { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: $0) }
            .first?.appendingPathComponent("widget")
    }()

    static func imageURL(_ name: String) -> URL? { url?.appendingPathComponent("images").appendingPathComponent(name) }

    static func load() -> [WidgetCard]? {
        guard let file = url?.appendingPathComponent("cards.json"), let data = try? Data(contentsOf: file) else { return nil }
        return try? JSONDecoder().decode([WidgetCard].self, from: data)
    }

    private static func profileGroups() -> [String] {
        guard let file = Bundle.main.url(forResource: "embedded", withExtension: "mobileprovision"),
              let data = try? Data(contentsOf: file) else { return [] }
        return groups(inProfile: data)
    }

    /// Il profilo è un plist dentro un file firmato.
    static func groups(inProfile data: Data) -> [String] {
        guard let start = data.range(of: Data("<?xml".utf8)),
              let end = data.range(of: Data("</plist>".utf8), in: start.lowerBound..<data.endIndex),
              let root = try? PropertyListSerialization.propertyList(from: Data(data[start.lowerBound..<end.upperBound]), format: nil) as? [String: Any],
              let entitlements = root["Entitlements"] as? [String: Any] else { return [] }
        return entitlements["com.apple.security.application-groups"] as? [String] ?? []
    }
}
