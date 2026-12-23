import SwiftUI

/// Il codice da far leggere in cassa: luminosità al massimo e schermo acceso finché è aperto.
struct ShowCardView: View {
    @Environment(CardStore.self) private var store
    @Environment(Nearby.self) private var nearby
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var phase
    let id: String
    @State private var rotated = false
    @State private var editing = false
    @State private var showBack = false
    @State private var previousBrightness: CGFloat?

    var body: some View {
        if let card = store.find(id) { page(card) } else { Color.clear.onAppear { dismiss() } }
    }

    private func page(_ card: Card) -> some View {
        let matrix = card.format.flatMap { BarcodeEncoder.encode(card.number, $0) }
        return VStack(spacing: 20) {
            HStack(spacing: 14) {
                CardIcon(card: card, size: 58)
                VStack(alignment: .leading, spacing: 2) {
                    Text(card.name).font(.title2.bold()).lineLimit(2)
                    Text(([card.format?.label ?? card.formatName] + card.labels).joined(separator: " · "))
                        .font(.subheadline).opacity(0.8)
                }
                Spacer(minLength: 0)
            }
            .foregroundStyle(card.onColor)
            .padding(.horizontal, 6)

            code(card, matrix)

            if card.note != nil || card.expiry != nil { details(card) }

            HStack {
                if matrix?.isLinear == true {
                    Button("Ruota il codice", systemImage: "rotate.right") { rotated.toggle() }.glassButton()
                }
                if card.backImage != nil {
                    Button("Retro", systemImage: "rectangle.on.rectangle") { showBack = true }.glassButton()
                }
            }
            .controlSize(.large)
        }
        .padding(16)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        // Vetro e scritte seguono il colore della tessera, non il tema del telefono.
        .environment(\.colorScheme, card.usesDarkText ? .light : .dark)
        .background(Color(argb: card.color), ignoresSafeAreaEdges: .all)
        .navigationBarTitleDisplayMode(.inline)
        .toolbarColorScheme(card.usesDarkText ? .light : .dark, for: .navigationBar)
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button(card.favorite ? "Togli dalle preferite" : "Aggiungi alle preferite",
                       systemImage: card.favorite ? "star.fill" : "star") { store.toggleFavorite(id) }
                Button("Modifica", systemImage: "pencil") { editing = true }
                Menu("Altro", systemImage: "ellipsis") {
                    Button(card.archived ? "Togli dall'archivio" : "Archivia", systemImage: "archivebox") {
                        store.setArchived(id, !card.archived)
                    }
                    Button("Elimina", systemImage: "trash", role: .destructive) {
                        store.moveToTrash(id)
                        dismiss()
                    }
                }
            }
        }
        .tint(card.onColor)
        .sheet(isPresented: $editing) {
            NavigationStack { CardFormView(card: card) { editing = false } }
        }
        .sheet(isPresented: $showBack) {
            if let url = store.imageURL(card.backImage), let image = UIImage(contentsOfFile: url.path) {
                Image(uiImage: image).resizable().scaledToFit().padding().presentationDetents([.medium, .large])
            }
        }
        .onAppear {
            bright()
            store.markUsed(id)
            nearby.cardShown(id)
        }
        .task { await IconRefresher.cardShown(id, store) }
        .onDisappear {
            restoreBrightness()
            nearby.cardClosed()
        }
        .onChange(of: phase) { _, phase in
            if phase == .active { bright() } else { restoreBrightness(); nearby.cardClosed() }
        }
    }

    /// Sempre nero su bianco pieno, anche con il tema scuro: il vetro disturberebbe lo scanner.
    private func code(_ card: Card, _ matrix: BarcodeMatrix?) -> some View {
        VStack(spacing: 12) {
            if let matrix {
                GeometryReader { geo in
                    let size = rotated && matrix.isLinear ? CGSize(width: geo.size.height, height: geo.size.width) : geo.size
                    BarcodeView(matrix: matrix)
                        .frame(width: size.width, height: size.height)
                        .rotationEffect(rotated && matrix.isLinear ? .degrees(90) : .zero)
                        .position(x: geo.size.width / 2, y: geo.size.height / 2)
                }
                .accessibilityElement()
                .accessibilityLabel("Codice della tessera \(card.name)")
            } else {
                Spacer()
                Label("Questo codice non si può disegnare: detta il numero alla cassa.", systemImage: "exclamationmark.triangle")
                    .font(.subheadline)
                Spacer()
            }
            Text(card.number)
                .font(.system(card.number.count > 20 ? .footnote : .title2, design: .monospaced).weight(.semibold))
                .multilineTextAlignment(.center).lineLimit(3).minimumScaleFactor(0.6).textSelection(.enabled)
        }
        .foregroundStyle(.black)
        .padding(.vertical, 20).padding(.horizontal, 4)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(.white, in: RoundedRectangle(cornerRadius: 32, style: .continuous))
    }

    private func details(_ card: Card) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            if let date = card.expiryDate {
                Label("Scadenza: \(date.formatted(date: .long, time: .omitted))", systemImage: "calendar")
            }
            if let note = card.note { Label(note, systemImage: "note.text").lineLimit(4) }
        }
        .font(.subheadline)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .glassPanel(cornerRadius: 22)
    }

    private func bright() {
        UIApplication.shared.isIdleTimerDisabled = true
        guard previousBrightness == nil else { return }
        previousBrightness = UIScreen.main.brightness
        UIScreen.main.brightness = 1
    }

    private func restoreBrightness() {
        UIApplication.shared.isIdleTimerDisabled = false
        if let value = previousBrightness { UIScreen.main.brightness = value }
        previousBrightness = nil
    }
}

/// Barre disegnate a pixel interi, senza sfumature ai bordi.
struct BarcodeView: View {
    @Environment(\.displayScale) private var displayScale
    let matrix: BarcodeMatrix

    var body: some View {
        Canvas(opaque: true) { context, size in
            context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.white))
            let pixels = CGSize(width: size.width * displayScale, height: size.height * displayScale)
            let layout = BarcodeLayout(matrix, max: pixels)
            let x = ((pixels.width - layout.codeSize.width) / 2).rounded(.down)
            let y = ((pixels.height - layout.codeSize.height) / 2).rounded(.down)
            var bars = Path()
            for bar in layout.bars(matrix) {
                bars.addRect(CGRect(x: (x + bar.minX) / displayScale, y: (y + bar.minY) / displayScale,
                                    width: bar.width / displayScale, height: bar.height / displayScale))
            }
            context.fill(bars, with: .color(.black), style: FillStyle(antialiased: false))
        }
    }
}
