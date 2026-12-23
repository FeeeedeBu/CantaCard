import SwiftUI

struct ArchiveView: View {
    @Environment(CardStore.self) private var store
    let open: (String) -> Void

    var body: some View {
        let cards = CardQuery.sorted(store.cards.filter(\.archived), order: .NAME)
        List(cards) { card in
            Button { open(card.id) } label: { CardRow(card: card, detail: card.format?.label ?? card.formatName) }
                .buttonStyle(.plain)
                .swipeActions {
                    Button("Togli dall'archivio", systemImage: "tray.and.arrow.up") { store.setArchived(card.id, false) }.tint(.brand)
                }
        }
        .overlay {
            if cards.isEmpty {
                ContentUnavailableView("Archivio vuoto", systemImage: "archivebox",
                                       description: Text("Qui stanno le tessere che usi di rado: si archiviano dal menu della tessera."))
            }
        }
        .navigationTitle("Archivio")
    }
}

struct TrashView: View {
    @Environment(CardStore.self) private var store
    @State private var deleting: Set<String> = []

    var body: some View {
        let cards = store.trash
        List {
            if !cards.isEmpty {
                Section {
                    ForEach(cards) { card in
                        HStack {
                            CardRow(card: card, detail: remaining(card))
                            Spacer()
                            Button("Ripristina") { store.restoreFromTrash(card.id) }.glassButton()
                        }
                        .swipeActions { Button("Elimina", systemImage: "trash", role: .destructive) { deleting = [card.id] } }
                    }
                } footer: { Text("Le tessere eliminate restano qui per 30 giorni, poi si eliminano da sole.") }
            }
        }
        .overlay { if cards.isEmpty { ContentUnavailableView("Il cestino è vuoto", systemImage: "trash") } }
        .navigationTitle("Cestino")
        .toolbar {
            if !cards.isEmpty { Button("Svuota", role: .destructive) { deleting = Set(cards.map(\.id)) } }
        }
        .alert("Eliminare per sempre?", isPresented: Binding { !deleting.isEmpty } set: { if !$0 { deleting = [] } }) {
            Button("Elimina per sempre", role: .destructive) { store.deleteForever(deleting) }
            Button("Annulla", role: .cancel) {}
        } message: { Text("Non si potrà più ripristinare.") }
    }

    private func remaining(_ card: Card) -> String {
        let days = max(0, (card.trashedAt + Card.trashMs - Card.now()) / 86_400_000)
        return days == 1 ? "Ancora 1 giorno" : "Ancora \(days) giorni"
    }
}

private struct CardRow: View {
    let card: Card
    let detail: String

    var body: some View {
        HStack(spacing: 12) {
            CardIcon(card: card, size: 40).background(Color(argb: card.color), in: Circle())
            VStack(alignment: .leading) {
                Text(card.name).font(.headline)
                Text(detail).font(.subheadline).foregroundStyle(.secondary)
            }
        }
        .contentShape(Rectangle())
    }
}
