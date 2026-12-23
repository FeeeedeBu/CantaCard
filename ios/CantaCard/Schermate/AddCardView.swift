import SwiftUI

/// Aggiunta: prima il negozio, poi il modulo con la fotocamera già aperta.
struct AddCardView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""
    @State private var path: [Choice] = []

    enum Choice: Hashable { case store(String), other }

    var body: some View {
        let found = Catalog.bundled.search(query)
        NavigationStack(path: $path) {
            List {
                NavigationLink(value: Choice.other) {
                    Label("Altro negozio", systemImage: "plus.circle.fill").font(.headline).foregroundStyle(Color.brand)
                }
                section("Altre tessere", found.filter(\.generic))
                section("Negozi", found.filter { !$0.generic })
            }
            .searchable(text: $query, prompt: "Cerca il negozio")
            .navigationTitle("Scegli il negozio")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Annulla") { dismiss() } } }
            .navigationDestination(for: Choice.self) { choice in
                switch choice {
                case .other: CardFormView(store: nil, name: query) { dismiss() }
                case .store(let id): CardFormView(store: Catalog.bundled.find(id), name: nil) { dismiss() }
                }
            }
        }
        #if DEBUG
        .task { if Demo.screen == "modulo" { path = [.store("conad")] } }
        #endif
    }

    @ViewBuilder private func section(_ title: String, _ stores: [Store]) -> some View {
        if !stores.isEmpty {
            Section(title) {
                ForEach(stores) { store in
                    NavigationLink(value: Choice.store(store.id)) {
                        HStack(spacing: 12) {
                            Text(Card.initial(of: store.name)).font(.headline).foregroundStyle(.white)
                                .frame(width: 36, height: 36)
                                .background(Color(argb: store.color ?? CardColors.forName(store.name)), in: Circle())
                                .accessibilityHidden(true)
                            Text(store.name)
                        }
                    }
                }
            }
        }
    }
}
