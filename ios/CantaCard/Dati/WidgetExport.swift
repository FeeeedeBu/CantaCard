import Foundation
import WidgetKit

/// Copia per i widget nome, colore e immagine delle tessere attive nella cartella in comune.
@MainActor
enum WidgetExport {
    static var available: Bool { SharedFolder.url != nil }

    static func run(_ store: CardStore) {
        guard let folder = SharedFolder.url else { return }
        let order = UserDefaults.standard.string(forKey: "ordine").flatMap(SortOrder.init) ?? .RECENT
        let cards = cards(store.cards, order: order)
        if SharedFolder.load() == cards { return }
        let files = FileManager.default, images = folder.appendingPathComponent("images")
        do {
            try files.createDirectory(at: images, withIntermediateDirectories: true)
            let used = Set(cards.compactMap(\.image))
            // Un'immagine cambiata ha un nome nuovo: si copiano solo quelle che mancano.
            for name in used {
                let target = images.appendingPathComponent(name)
                if let source = store.imageURL(name), !files.fileExists(atPath: target.path) { try? files.copyItem(at: source, to: target) }
            }
            try JSONEncoder().encode(cards).write(to: folder.appendingPathComponent("cards.json"), options: .atomic)
            for name in try files.contentsOfDirectory(atPath: images.path) where !used.contains(name) {
                try? files.removeItem(at: images.appendingPathComponent(name))
            }
            WidgetCenter.shared.reloadAllTimelines()
        } catch {
            // I widget restano come prima: si riprova al prossimo cambiamento.
        }
    }

    static func cards(_ cards: [Card], order: SortOrder) -> [WidgetCard] {
        CardQuery.quickAccess(cards, order: order).map { WidgetCard(id: $0.id, name: $0.name, color: $0.color, image: $0.image) }
    }
}
