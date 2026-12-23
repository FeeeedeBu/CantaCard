import SwiftUI

@main
struct CantaCardApp: App {
    @Environment(\.scenePhase) private var phase
    @State private var store: CardStore
    @State private var nearby: Nearby

    init() {
        #if DEBUG
        let store = Demo.store() ?? CardStore()
        #else
        let store = CardStore()
        #endif
        _store = State(initialValue: store)
        _nearby = State(initialValue: Nearby(cards: store))
    }

    var body: some Scene {
        WindowGroup {
            root
                .environment(store)
                .environment(nearby)
                .tint(.brand)
                .onChange(of: store.snapshot, initial: true) { WidgetExport.run(store) }
                // Anche uscendo: intanto può essere cambiato l'ordine.
                .onChange(of: phase) { WidgetExport.run(store) }
        }
    }

    @ViewBuilder private var root: some View {
        #if DEBUG
        if Demo.screen == "widget" { Demo.widgets(store) } else { CardListView() }
        #else
        CardListView()
        #endif
    }
}

#if DEBUG
/// Tessere finte per le schermate di prova: `-demo lista|tessera|qr|negozi|modulo|vicine|impostazioni|widget`.
@MainActor
enum Demo {
    static let screen = UserDefaults.standard.string(forKey: "demo")

    static func store() -> CardStore? {
        guard screen != nil else { return nil }
        let folder = URL.temporaryDirectory.appendingPathComponent("demo-\(UUID().uuidString)")
        let store = CardStore(folder: folder)
        let samples: [(String, String, String, CodeFormat, Bool, String?)] = [
            ("pane", "Panetteria Rossi", "8012345004515", .EAN_13, true, "Spesa"),
            ("caffe", "Caffè Centrale", "https://example.com/tessera/123", .QR_CODE, true, nil),
            ("libri", "Libreria del Corso", "CARD-0042-XY", .CODE_128, false, "Tempo libero"),
            ("palestra", "Palestra Fit", "ABC12345", .CODE_39, false, "Tempo libero"),
            ("ferro", "Ferramenta Bianchi", "4006381333931", .EAN_13, false, nil),
            ("erbe", "Erboristeria Verde", "96385074", .EAN_8, false, "Spesa"),
        ]
        for (i, s) in samples.enumerated() {
            var card = Card(id: s.0, name: s.1, number: s.2, formatName: s.3.rawValue, color: CardColors.palette[(i * 5 + 1) % 12])
            card.favorite = s.4
            card.labels = [s.5].compactMap { $0 }
            card.lastUsed = Card.now() - Int64(i) * 1000
            if s.0 == "palestra" { card.expiry = Card.formatDate(.now.addingTimeInterval(12 * 86_400)) }
            store.save(card)
        }
        // Con la posizione del simulatore accanto a un supermercato e a una farmacia.
        if screen == "vicine" || screen == "widget" {
            for (id, name, format) in [("conad", "Conad", CodeFormat.EAN_13), ("tesserasanitaria", "Tessera sanitaria", .CODE_39)] {
                var card = Card(id: id, name: name, number: "4006381333931", formatName: format.rawValue,
                                color: CardColors.automatic(name: name, store: Catalog.bundled.find(id)))
                card.storeId = id
                store.save(card)
            }
        }
        return store
    }

    /// I widget dentro l'app, nelle misure di un iPhone.
    static func widgets(_ store: CardStore) -> some View {
        let cards = WidgetExport.cards(store.cards, order: .RECENT)
        let image = { (card: WidgetCard) in Images.load(store.imageURL(card.image)) }
        let shape = RoundedRectangle(cornerRadius: 24)
        return VStack(spacing: 20) {
            FavoritesWidgetView(cards: cards, rows: 1, image: image).padding(12)
                .frame(width: 364, height: 170).background(Color(uiColor: .systemBackground), in: shape)
            HStack(spacing: 24) {
                CardWidgetView(card: cards.first, missing: "", image: image).padding(16)
                    .frame(width: 170, height: 170).background(Color(argb: cards.first?.color ?? 0), in: shape)
                CardWidgetView(card: nil, missing: "Tieni premuto e scegli la tessera", image: image).padding(16)
                    .frame(width: 170, height: 170).background(Color(uiColor: .systemBackground), in: shape)
            }
            FavoritesWidgetView(cards: cards, rows: 3, image: image).padding(12)
                .frame(width: 364, height: 382).background(Color(uiColor: .systemBackground), in: shape)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color.gray.opacity(0.4))
        .task { await IconRefresher.fillMissing(store) }
    }
}
#endif
