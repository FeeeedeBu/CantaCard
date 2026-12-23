import SwiftUI

@main
struct CantaCardApp: App {
    @State private var store: CardStore

    init() {
        #if DEBUG
        _store = State(initialValue: Demo.store() ?? CardStore())
        #else
        _store = State(initialValue: CardStore())
        #endif
    }

    var body: some Scene {
        WindowGroup {
            CardListView()
                .environment(store)
                .tint(.brand)
        }
    }
}

#if DEBUG
/// Tessere finte per le schermate di prova: `-demo lista|tessera|qr|negozi|modulo`.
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
        return store
    }
}
#endif
