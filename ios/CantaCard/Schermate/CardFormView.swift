import PhotosUI
import SwiftUI

/// Modulo di aggiunta e modifica.
struct CardFormView: View {
    @Environment(CardStore.self) private var cards
    @State private var draft: Card
    /// `nil` = proposto dal negozio o dal numero.
    @State private var format: CodeFormat?
    @State private var color: UInt32?
    @State private var labels: String
    @State private var note: String
    @State private var expiry: Date?
    @State private var scanning = false
    @State private var photo: PhotosPickerItem?
    @State private var message: String?
    @State private var duplicate: Card?
    /// Il logo del negozio, se la tessera non ha ancora un'immagine.
    @State private var icon: StoreIcon?
    @State private var iconColor: UInt32?

    private let isNew: Bool
    private let shop: Store?
    private let done: () -> Void

    /// Nuova tessera.
    init(store: Store?, name: String?, done: @escaping () -> Void) {
        let name = store?.name ?? name ?? ""
        var card = Card(name: name, number: "", formatName: CodeFormat.CODE_128.rawValue, color: 0)
        card.storeId = store?.id
        self.init(card, new: true, store: store, done: done)
    }

    /// Modifica.
    init(card: Card, done: @escaping () -> Void) {
        self.init(card, new: false, store: Catalog.bundled.find(card.storeId), done: done)
    }

    private init(_ card: Card, new: Bool, store: Store?, done: @escaping () -> Void) {
        isNew = new
        shop = store
        self.done = done
        _draft = State(initialValue: card)
        _format = State(initialValue: new ? nil : card.format)
        // Se il colore viene dal logo salvato lo si scopre in `loadIcon`.
        let automatic = new || ((card.image == nil || card.siteIcon) && CardColors.isAutomatic(card.color, name: card.name, store: store))
        _color = State(initialValue: automatic ? nil : card.color)
        _labels = State(initialValue: card.labels.joined(separator: ", "))
        _note = State(initialValue: card.note ?? "")
        _expiry = State(initialValue: card.expiryDate)
        #if DEBUG
        _scanning = State(initialValue: new && Demo.screen == nil)
        #else
        _scanning = State(initialValue: new)
        #endif
    }

    private var chosenFormat: CodeFormat { format ?? shop?.format ?? CardInput.guessFormat(draft.number) }
    private var chosenColor: UInt32 { color ?? iconColor ?? CardColors.automatic(name: draft.name, store: shop) }

    var body: some View {
        Form {
            Section {
                if let shop {
                    HStack(spacing: 12) {
                        StoreLogo(store: shop, size: 44)
                        Text(shop.name).font(.headline)
                    }
                }
                TextField("Nome", text: $draft.name)
                TextField("Numero della tessera", text: $draft.number)
                    .autocorrectionDisabled().textInputAutocapitalization(.never)
                    .font(.body.monospaced())
                Picker("Formato", selection: Binding { chosenFormat } set: { format = $0 }) {
                    // Un formato di una versione futura resta com'è finché non se ne sceglie un altro.
                    ForEach(CodeFormat.allCases) { Text($0.label).tag($0) }
                }
            } header: { Text("Tessera") } footer: {
                if let matrix = preview { BarcodeView(matrix: matrix).frame(height: 120).clipShape(.rect(cornerRadius: 16)).padding(.top, 8) }
            }
            Section {
                Button("Scansiona con la fotocamera", systemImage: "barcode.viewfinder") { scanning = true }
                PhotosPicker(selection: $photo, matching: .images) { Label("Leggi il codice da una foto", systemImage: "photo") }
            }
            Section("Aspetto") {
                Toggle("Preferita", isOn: $draft.favorite)
                ColorPicker("Colore", selection: Binding { Color(argb: chosenColor) } set: { color = $0.argb }, supportsOpacity: false)
                if color != nil { Button("Usa il colore automatico") { color = nil } }
            }
            Section("Altro") {
                Toggle("Scadenza", isOn: Binding { expiry != nil } set: { expiry = $0 ? .now : nil })
                if let date = expiry {
                    DatePicker("Scade il", selection: Binding { date } set: { expiry = $0 }, displayedComponents: .date)
                }
                TextField("Etichette, separate da virgole", text: $labels)
                TextField("Note", text: $note, axis: .vertical).lineLimit(1...6)
            }
        }
        .scrollDismissesKeyboard(.interactively)
        .navigationTitle(isNew ? "Nuova tessera" : "Modifica tessera")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if !isNew { ToolbarItem(placement: .cancellationAction) { Button("Annulla", action: done) } }
            ToolbarItem(placement: .confirmationAction) { Button("Salva") { save() } }
        }
        .fullScreenCover(isPresented: $scanning) {
            ScannerView { use($0) }
        }
        .task { await loadIcon() }
        .onChange(of: photo) { _, item in
            guard let item else { return }
            photo = nil
            Task {
                guard let data = try? await item.loadTransferable(type: Data.self),
                      let code = await PhotoReader.read(data) else {
                    message = "Nessun codice trovato in questa foto."
                    return
                }
                use(code)
            }
        }
        .alert("Controlla la tessera", isPresented: Binding { message != nil } set: { if !$0 { message = nil } }) {
            Button("OK") {}
        } message: { Text(message ?? "") }
        .alert("Tessera già presente", isPresented: Binding { duplicate != nil } set: { if !$0 { duplicate = nil } },
               presenting: duplicate) { _ in
            Button("Salva comunque") { save(evenIfDuplicate: true) }
            Button("Annulla", role: .cancel) {}
        } message: { Text("«\($0.name)» ha già questo numero.") }
    }

    private var preview: BarcodeMatrix? {
        BarcodeEncoder.encode(CardInput.normalize(draft.number, chosenFormat), chosenFormat)
    }

    private func loadIcon() async {
        guard let shop else { return }
        if draft.image == nil {
            icon = await SiteIcons.shared.icon(for: shop)
            iconColor = icon?.color(preferred: shop.color)
        } else if draft.siteIcon, let saved = Images.load(cards.imageURL(draft.image))?.cgImage {
            iconColor = IconColors.dominant(saved, preferred: shop.color)
            if color == iconColor { color = nil }
        }
    }

    private func use(_ code: ScannedCode) {
        draft.number = code.text
        format = code.format
    }

    private func save(evenIfDuplicate: Bool = false) {
        var card = draft
        let known = isNew || format != nil
        card.name = draft.name.trimmingCharacters(in: .whitespacesAndNewlines)
        if known {
            card.formatName = chosenFormat.rawValue
            card.number = CardInput.normalize(draft.number, chosenFormat)
        }
        if card.name.isEmpty { message = "Scrivi il nome del negozio."; return }
        if card.number.isEmpty { message = "Scansiona il codice o scrivi il numero."; return }
        if known, BarcodeEncoder.encode(card.number, chosenFormat) == nil {
            message = "Il numero non è valido per il formato \(chosenFormat.label): controlla le cifre o scegli un altro formato."
            return
        }
        // In modifica si avvisa solo se è la modifica a creare il doppione.
        let old = cards.find(card.id)
        let changed = old?.number != card.number || old?.formatName != card.formatName || old?.name != card.name
        if !evenIfDuplicate, changed,
           let same = CardQuery.findDuplicate(cards.cards, number: card.number, format: card.format,
                                              storeId: card.storeId, name: card.name, excluding: card.id) {
            duplicate = same
            return
        }
        card.color = chosenColor
        card.labels = Card.cleanLabels(labels.split(separator: ",").map(String.init))
        let text = note.trimmingCharacters(in: .whitespacesAndNewlines)
        card.note = text.isEmpty ? nil : text
        card.expiry = expiry.map(Card.formatDate)
        if isNew { card.createdAt = Card.now() }
        cards.save(card, icon: card.image == nil ? icon : nil)
        if let shop, icon != nil { IconRefresher.done(shop) }
        done()
    }
}
