import SwiftUI
import UniformTypeIdentifiers

struct CardListView: View {
    @Environment(CardStore.self) private var store
    @Environment(Nearby.self) private var nearby
    @Environment(\.scenePhase) private var phase
    @AppStorage("ordine") private var order = SortOrder.RECENT
    @State private var path: [Route] = []
    @State private var query = ""
    @State private var label: String?
    @State private var adding = false
    @State private var importing = false
    @State private var exporting: ZipFile?
    @State private var pending: PendingRestore?
    @State private var message: String?

    enum Route: Hashable { case card(String), archive, trash, settings }

    struct PendingRestore {
        var content: BackupFormat.Content
        var images: [String: Data]
    }

    private var active: [Card] { store.cards.filter { !$0.archived } }

    private var visible: [Card] {
        // La ricerca trova anche le archiviate.
        let base = query.isEmpty ? active : store.cards
        let labelled = label.map { l in base.filter { $0.labels.contains { $0.caseInsensitiveCompare(l) == .orderedSame } } } ?? base
        return CardQuery.sorted(CardQuery.filter(labelled, query: query), order: order)
    }

    var body: some View {
        NavigationStack(path: $path) {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    header
                    if active.isEmpty && query.isEmpty { empty } else { content }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 24)
            }
            .background(Color(uiColor: .systemGroupedBackground))
            .navigationBarTitleDisplayMode(.inline)
            .searchable(text: $query, prompt: "Cerca tessere")
            .toolbar { toolbar }
            .navigationDestination(for: Route.self) { route in
                switch route {
                case .card(let id): ShowCardView(id: id)
                case .archive: ArchiveView { path.append(.card($0)) }
                case .trash: TrashView()
                case .settings: SettingsView()
                }
            }
            .fileImporter(isPresented: $importing, allowedContentTypes: [.zip]) { readBackup($0) }
        }
        .sheet(isPresented: $adding) { AddCardView() }
        .fileExporter(isPresented: Binding { exporting != nil } set: { if !$0 { exporting = nil } },
                      document: exporting, contentType: .zip, defaultFilename: exportName) { result in
            if case .failure = result { message = "Backup non riuscito: prova a salvarlo in un'altra cartella." }
        }
        .confirmationDialog("Ripristina backup", isPresented: Binding { pending != nil } set: { if !$0 { pending = nil } },
                            titleVisibility: .visible, presenting: pending) { backup in
            Button("Aggiungi alle attuali") { restore(backup, .add) }
            Button("Sostituisci tutte", role: .destructive) { restore(backup, .replace) }
            Button("Annulla", role: .cancel) {}
        } message: { backup in
            Text("Il backup contiene \(count(backup.content.cards.count)).")
        }
        .alert("CantaCard", isPresented: Binding { message != nil } set: { if !$0 { message = nil } }) {
            Button("OK") {}
        } message: { Text(message ?? "") }
        .alert("Attenzione", isPresented: Binding { store.problem != nil } set: { if !$0 { store.problem = nil } }) {
            Button("OK") {}
        } message: { Text(store.problem ?? "") }
        .onChange(of: phase == .active && path.isEmpty, initial: true) { _, open in
            if open { nearby.listOpened() } else { nearby.listClosed() }
        }
        .task { await IconRefresher.fillMissing(store) }
        // Dai widget: cantacard://card/<id>.
        .onOpenURL { url in
            guard url.scheme == "cantacard", url.host() == "card", store.find(url.lastPathComponent) != nil else { return }
            adding = false
            path = [.card(url.lastPathComponent)]
        }
        #if DEBUG
        .task {
            switch Demo.screen {
            case "tessera": path = [.card("pane")]
            case "qr": path = [.card("caffe")]
            case "negozi", "modulo": adding = true
            case "impostazioni": path = [.settings]
            default: break
            }
        }
        #endif
    }

    // MARK: Contenuto

    private var header: some View {
        HStack(spacing: 12) {
            Image("Logo").resizable().scaledToFit().frame(width: 68, height: 68).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 0) {
                // Il file è in grassetto, ma il suo nome interno è rimasto "Regular".
                Text("CantaCard").font(.custom("Baloo2-Regular", size: 34, relativeTo: .largeTitle)).foregroundStyle(Color.brand)
                Text(count(active.count)).font(.subheadline).foregroundStyle(.secondary)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }

    @ViewBuilder private var content: some View {
        let labels = CardQuery.labels(active)
        if !labels.isEmpty && query.isEmpty {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    chip("Tutte", nil)
                    ForEach(labels, id: \.self) { chip($0, $0) }
                }
            }
        }
        if visible.isEmpty {
            if query.isEmpty {
                Text("Nessuna tessera con questa etichetta.").foregroundStyle(.secondary)
            } else {
                ContentUnavailableView.search(text: query)
            }
        }
        if query.isEmpty && label == nil { nearbyRow }
        section("Preferite", visible.filter(\.favorite))
        section("Le tue tessere", visible.filter { !$0.favorite })
    }

    @ViewBuilder private var nearbyRow: some View {
        let near = nearby.row.compactMap(store.find)
        if nearby.showsInvite {
            NearbyInvite()
        } else if !near.isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                Label("Qui vicino", systemImage: "location.fill").font(.headline).foregroundStyle(Color.brand)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 12) {
                        ForEach(near) { card in
                            NavigationLink(value: Route.card(card.id)) { CardTile(card: card).frame(width: 168) }
                                .buttonStyle(.plain)
                                .contextMenu {
                                    if nearby.hideable.contains(card.id) {
                                        Button("Non mostrarla qui", systemImage: "location.slash") { nearby.hideHere(card.id) }
                                    }
                                }
                        }
                    }
                }
                .scrollClipDisabled()
            }
        }
    }

    @ViewBuilder private func section(_ title: String, _ cards: [Card]) -> some View {
        if !cards.isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                Text(title).font(.headline).foregroundStyle(.secondary)
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 150), spacing: 12)], spacing: 12) {
                    ForEach(cards) { card in
                        NavigationLink(value: Route.card(card.id)) { CardTile(card: card) }
                            .buttonStyle(.plain)
                            .contextMenu {
                                Button(card.favorite ? "Togli dalle preferite" : "Aggiungi alle preferite",
                                       systemImage: card.favorite ? "star.slash" : "star") { store.toggleFavorite(card.id) }
                                Button(card.archived ? "Togli dall'archivio" : "Archivia", systemImage: "archivebox") {
                                    store.setArchived(card.id, !card.archived)
                                }
                                Button("Elimina", systemImage: "trash", role: .destructive) { store.moveToTrash(card.id) }
                            }
                    }
                }
            }
        }
    }

    private func chip(_ title: String, _ value: String?) -> some View {
        let selected = label == value
        return Button(title) { label = value }
            .font(.subheadline.weight(.semibold))
            .padding(.horizontal, 16).padding(.vertical, 9)
            .foregroundStyle(selected ? Color(uiColor: .systemBackground) : .primary)
            .background(selected ? Color.brand : Color(uiColor: .secondarySystemGroupedBackground), in: Capsule())
            .buttonStyle(.plain)
            .accessibilityAddTraits(selected ? .isSelected : [])
    }

    private var empty: some View {
        ContentUnavailableView {
            Label("Nessuna tessera", systemImage: "creditcard")
        } description: {
            Text("Aggiungi la prima tessera, o ripristina un backup fatto su un altro telefono, anche Android.")
        } actions: {
            Button { adding = true } label: { Text("Aggiungi tessera").foregroundStyle(Color(uiColor: .systemBackground)) }
                .glassProminentButton()
            Button("Ripristina backup") { importing = true }.glassButton()
        }
        .padding(.top, 60)
    }

    @ToolbarContentBuilder private var toolbar: some ToolbarContent {
        ToolbarItem(placement: .topBarTrailing) {
            Menu("Altro", systemImage: "ellipsis") {
                Picker("Ordina", selection: $order) {
                    Text("Usate di recente").tag(SortOrder.RECENT)
                    Text("Per nome").tag(SortOrder.NAME)
                    Text("Personalizzato").tag(SortOrder.MANUAL)
                }
                Section {
                    Button("Archivio", systemImage: "archivebox") { path.append(.archive) }
                    Button("Cestino", systemImage: "trash") { path.append(.trash) }
                }
                Section {
                    Button("Esporta backup", systemImage: "square.and.arrow.up") { export() }
                        .disabled(store.cards.isEmpty)
                    Button("Ripristina backup", systemImage: "square.and.arrow.down") { importing = true }
                }
                Button("Impostazioni", systemImage: "gearshape") { path.append(.settings) }
            }
        }
        if #available(iOS 26.0, *) {
            DefaultToolbarItem(kind: .search, placement: .bottomBar)
            ToolbarSpacer(.fixed, placement: .bottomBar)
        }
        ToolbarItem(placement: .bottomBar) {
            Button("Aggiungi tessera", systemImage: "plus") { adding = true }
                .glassProminentButton()
                .tint(.coral)
        }
    }

    // MARK: Backup

    private var exportName: String { "CantaCard-\(Card.formatDate(.now)).zip" }

    private func count(_ n: Int) -> String { n == 1 ? "1 tessera" : "\(n) tessere" }

    private func export() {
        do { exporting = ZipFile(data: try store.exportBackup()) } catch { message = "Backup non riuscito." }
    }

    private func readBackup(_ result: Result<URL, Error>) {
        guard case .success(let url) = result else { return }
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        guard let data = try? Data(contentsOf: url), let zip = BackupZip.read(data),
              let content = try? BackupFormat.decode(zip.json) else {
            message = "Questo file non è un backup di CantaCard."
            return
        }
        let backup = PendingRestore(content: content, images: zip.images)
        if store.cards.isEmpty { restore(backup, .add) } else { pending = backup }
    }

    private func restore(_ backup: PendingRestore, _ mode: RestoreMode) {
        let result = store.restore(backup.content, images: backup.images, mode: mode)
        var lines = ["Aggiunte: \(result.added)."]
        if result.updated > 0 { lines.append("Aggiornate: \(result.updated).") }
        if result.duplicates > 0 { lines.append("Già presenti: \(result.duplicates).") }
        if backup.content.skipped > 0 { lines.append("Illeggibili: \(backup.content.skipped).") }
        if backup.content.isNewer { lines.append("Il backup viene da una versione più recente: qualche dato potrebbe mancare.") }
        message = lines.joined(separator: "\n")
    }
}

struct CardTile: View {
    let card: Card

    var body: some View {
        VStack(spacing: 8) {
            CardIcon(card: card, size: 52)
            Text(card.name).font(.headline).lineLimit(2).multilineTextAlignment(.center).minimumScaleFactor(0.8)
            if let expiry = card.expiryText {
                Text(expiry).font(.caption.weight(.semibold)).foregroundStyle(Color(argb: 0xFF3D2A00))
                    .padding(.horizontal, 10).padding(.vertical, 3).background(Color.sun, in: Capsule())
            }
        }
        .foregroundStyle(card.onColor)
        .padding(12)
        .frame(maxWidth: .infinity, minHeight: 136)
        .background(Color(argb: card.color), in: RoundedRectangle(cornerRadius: 24, style: .continuous))
        .overlay(alignment: .topTrailing) {
            if card.favorite {
                Image(systemName: "star.fill").font(.footnote).foregroundStyle(card.onColor).padding(14)
                    .accessibilityLabel("Preferita")
            }
        }
        .contentShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
    }
}

/// Il file scritto da "Esporta backup".
struct ZipFile: FileDocument {
    static let readableContentTypes: [UTType] = [.zip]
    var data: Data

    init(data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws { data = configuration.file.regularFileContents ?? Data() }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper { FileWrapper(regularFileWithContents: data) }
}
