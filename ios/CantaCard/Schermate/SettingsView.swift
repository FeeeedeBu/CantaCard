import SwiftUI

struct SettingsView: View {
    @Environment(CardStore.self) private var store
    @Environment(Nearby.self) private var nearby
    @AppStorage("loghi") private var logos = true
    @State private var forgetting = false

    var body: some View {
        List {
            Section {
                Toggle("Loghi dei negozi", isOn: $logos)
            } footer: { Text("Si scaricano dal sito di ogni negozio e restano sul telefono.") }

            nearbySection

            if !WidgetExport.available {
                Section("Widget") {
                    Text("Con questa installazione i widget non possono leggere le tessere: manca il gruppo condiviso tra app e widget.")
                        .font(.subheadline).foregroundStyle(.secondary)
                }
            }

            Section {
                LabeledContent("Versione", value: Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")
                LabeledContent("Catalogo negozi", value: "\(Catalog.bundled.version)")
            } footer: { Text("Niente account, pubblicità o tracciamento. Le tessere restano sul telefono e si aprono anche senza rete.") }
            Section {
                Link("Sito di CantaCard", destination: URL(string: "https://loller111.github.io/CantaCard/")!)
                Link("Codice sorgente", destination: URL(string: "https://github.com/LoLler111/CantaCard")!)
            } footer: { Text("Copyright © 2026 LoLler111. Software libero con licenza GNU GPL versione 3, senza alcuna garanzia.") }
        }
        .navigationTitle("Impostazioni")
        .task { await nearby.loadStatus() }
        .alert("Dimenticare i luoghi?", isPresented: $forgetting) {
            Button("Dimentica", role: .destructive) { store.forgetPlaces() }
            Button("Annulla", role: .cancel) {}
        } message: { Text("Le tessere non ricorderanno più dove le hai aperte.") }
    }

    private var nearbySection: some View {
        Section {
            Toggle(isOn: Binding { nearby.storesOn } set: { nearby.setStores($0) }) {
                title("Negozi delle catene", "Riconosce i punti vendita delle catene, le farmacie e le biblioteche. Scarica le posizioni (meno di 1 MB), ricontrollate ogni due settimane.")
            }
            Toggle(isOn: Binding { nearby.learnedOn } set: { nearby.setLearned($0) }) {
                title("Impara dove usi le tessere", "Ricorda i negozi in cui apri una tessera in almeno due giorni diversi.")
            }
            if nearby.storesOn || nearby.learnedOn { status }
            let places = store.cards.reduce(0) { $0 + $1.places.filter { !$0.hidden }.count }
            if places > 0 {
                Button("Dimentica i luoghi imparati (\(places))", role: .destructive) { forgetting = true }
            }
        } header: { Text("Tessere vicine") } footer: {
            VStack(alignment: .leading, spacing: 6) {
                Text("In cima alla lista le tessere dei negozi in cui ti trovi. La posizione si legge solo con l'app aperta e non esce dal telefono; i luoghi imparati finiscono anche nel backup.")
                Link("Posizioni dei negozi © contributori di OpenStreetMap (ODbL)", destination: URL(string: "https://www.openstreetmap.org/copyright")!)
                    .font(.footnote).multilineTextAlignment(.leading)
            }
        }
    }

    @ViewBuilder private var status: some View {
        switch nearby.permission {
        case .notAsked:
            Button("Consenti la posizione") { nearby.askPermission() }
        case .denied, .approximate:
            VStack(alignment: .leading, spacing: 8) {
                Text(nearby.permission == .denied
                     ? "Manca il permesso di posizione."
                     : "Serve la posizione esatta: quella approssimativa non distingue un negozio dall'altro.")
                Link("Apri Impostazioni di iOS", destination: URL(string: UIApplication.openSettingsURLString)!)
            }
        case .precise where nearby.storesOn:
            if nearby.downloading {
                HStack { Text("Scarico le posizioni dei negozi…"); Spacer(); ProgressView() }
            } else if nearby.downloadFailed {
                Button("Download non riuscito: riprova") { nearby.retryDownload() }
            } else if nearby.storeCount > 0 {
                LabeledContent("Posizioni", value: "\(nearby.storeCount.formatted()) luoghi, \(dataDate)")
            }
        case .precise: EmptyView()
        }
    }

    private var dataDate: String {
        let v = nearby.storeVersion
        return String(format: "%02d/%02d/%d", v % 100, v / 100 % 100, v / 10_000)
    }

    private func title(_ title: String, _ detail: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title)
            Text(detail).font(.footnote).foregroundStyle(.secondary)
        }
    }
}

/// Al posto di "Qui vicino" finché non si è risposto: la posizione si chiede solo da qui, mai all'avvio.
struct NearbyInvite: View {
    @Environment(Nearby.self) private var nearby

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top) {
                Label("Le tessere dei negozi qui vicino", systemImage: "location.fill").font(.headline).foregroundStyle(Color.brand)
                Spacer(minLength: 8)
                Button("Non mi interessa", systemImage: "xmark") { nearby.setStores(false) }
                    .labelStyle(.iconOnly).foregroundStyle(.secondary).buttonStyle(.plain)
                    .frame(width: 44, height: 44).contentShape(Rectangle()).padding(-12)
            }
            Text("Quando sei in un negozio, la sua tessera compare qui in cima. La tua posizione non esce dal telefono.")
                .font(.subheadline).foregroundStyle(.secondary)
            Button { nearby.askPermission() } label: {
                // Con il tema scuro il verde è chiaro: ci vuole una scritta scura.
                Text("Attiva").foregroundStyle(Color(uiColor: .systemBackground))
            }
            .glassProminentButton()
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(uiColor: .secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))
    }
}
