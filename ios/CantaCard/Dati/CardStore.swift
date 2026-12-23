import Foundation
import Observation

/// Le tessere in memoria e su disco (`Application Support/CantaCard/cards.json` e `images/`).
@MainActor @Observable
final class CardStore {
    private(set) var snapshot = CardSnapshot()
    /// Messaggio da mostrare se il salvataggio o la lettura non riescono.
    var problem: String?

    @ObservationIgnored let folder: URL
    private var file: URL { folder.appendingPathComponent("cards.json") }
    private var images: URL { folder.appendingPathComponent("images") }

    /// Senza quelle nel cestino.
    var cards: [Card] { snapshot.cards.filter { !$0.trashed } }
    var trash: [Card] { snapshot.cards.filter(\.trashed).sorted { $0.trashedAt > $1.trashedAt } }

    init(folder: URL = URL.applicationSupportDirectory.appendingPathComponent("CantaCard")) {
        self.folder = folder
        try? FileManager.default.createDirectory(at: images, withIntermediateDirectories: true)
        load()
        purgeExpired()
    }

    func find(_ id: String) -> Card? { snapshot.cards.first { $0.id == id && !$0.trashed } }

    func save(_ card: Card) {
        var edited = card
        edited.updatedAt = Card.now()
        update { s in
            if let i = s.cards.firstIndex(where: { $0.id == card.id }) { s.cards[i] = edited } else { s.cards.append(edited) }
            s.deleted[card.id] = nil
        }
    }

    /// Salva la tessera con il logo del negozio come immagine.
    func save(_ card: Card, icon: StoreIcon?) {
        var card = card
        if let icon, let name = write(icon.data, "png") {
            card.image = name
            card.siteIcon = true
        }
        save(card)
    }

    /// Logo riscaricato: vale solo se intanto l'immagine non è cambiata, e non conta come modifica.
    func replaceSiteIcon(_ card: Card, _ icon: StoreIcon, _ shop: Store) {
        let old = imageURL(card.image).flatMap { try? Data(contentsOf: $0) }
        guard old != icon.data, find(card.id)?.image == card.image, let name = write(icon.data, "png") else { return }
        let oldColor = StoreIcon(old)?.color(preferred: shop.color)
        update { s in
            guard let i = s.cards.firstIndex(where: { $0.id == card.id }) else { return }
            let color = s.cards[i].color
            if color == oldColor || CardColors.isAutomatic(color, name: card.name, store: shop) {
                s.cards[i].color = icon.color(preferred: shop.color) ?? CardColors.automatic(name: card.name, store: shop)
            }
            s.cards[i].image = name
            s.cards[i].siteIcon = true
        }
        removeUnusedImages([card.image, name].compactMap { $0 })
    }

    /// Luoghi in cui la tessera è stata aperta: non contano come modifica. `nil` = niente da cambiare.
    func changePlaces(_ id: String, _ change: ([CardPlace]) -> [CardPlace]?) {
        guard let card = find(id), let places = change(card.places) else { return }
        update { s in
            if let i = s.cards.firstIndex(where: { $0.id == id }) { s.cards[i].places = places }
        }
    }

    func forgetPlaces() {
        let today = LearnedPlaces.today()
        update { s in
            for i in s.cards.indices where !s.cards[i].places.isEmpty || s.cards[i].placesReset < today {
                s.cards[i].places = []
                s.cards[i].placesReset = today
            }
        }
    }

    func toggleFavorite(_ id: String) { modify(id) { $0.favorite.toggle() } }
    func setArchived(_ id: String, _ archived: Bool) { modify(id) { $0.archived = archived } }

    /// Nel cestino la tessera è anche archiviata, come nell'app Android.
    func moveToTrash(_ id: String) {
        modify(id) { $0.trashedAt = Card.now(); $0.archived = true }
    }

    func restoreFromTrash(_ id: String) {
        modify(id) { $0.trashedAt = 0; $0.archived = false }
    }

    func deleteForever(_ ids: Set<String>) {
        let gone = snapshot.cards.filter { $0.trashed && ids.contains($0.id) }
        if gone.isEmpty { return }
        update { s in
            s.cards.removeAll { ids.contains($0.id) && $0.trashed }
            for card in gone { s.deleted[card.id] = Card.now() }
        }
        removeUnusedImages(gone.flatMap(\.imageFiles))
    }

    /// Mostrata in cassa: non conta come modifica.
    func markUsed(_ id: String) {
        update { s in
            guard let i = s.cards.firstIndex(where: { $0.id == id }) else { return }
            s.cards[i].lastUsed = Card.now()
            s.cards[i].useCount += 1
        }
    }

    func imageURL(_ name: String?) -> URL? {
        guard let name, !name.contains("/") else { return nil }
        return images.appendingPathComponent(name)
    }

    // MARK: Backup

    func exportBackup() throws -> Data {
        var entries: [String: Data] = [:]
        for card in cards {
            if let url = imageURL(card.image), let data = try? Data(contentsOf: url) {
                entries[BackupFormat.imageEntry(card.id)] = data
            }
            if let url = imageURL(card.backImage), let data = try? Data(contentsOf: url) {
                entries[BackupFormat.backImageEntry(card.id)] = data
            }
        }
        let json = try BackupFormat.encode(cards, exportedAt: Card.now(), entries: Set(entries.keys))
        return BackupZip.write(json: json, images: entries)
    }

    func restore(_ content: BackupFormat.Content, images files: [String: Data], mode: RestoreMode) -> BackupMerge.Result {
        let previous = snapshot.cards.flatMap(\.imageFiles)
        let incoming = content.cards.map { card -> Card in
            var card = card
            card.image = store(files, card.image)
            card.backImage = store(files, card.backImage)
            return card
        }
        let result = BackupMerge.apply(snapshot, incoming: incoming, mode: mode, now: Card.now())
        update { $0 = result.snapshot }
        removeUnusedImages(previous + incoming.flatMap(\.imageFiles))
        return result
    }

    private func store(_ files: [String: Data], _ entry: String?) -> String? {
        entry.flatMap { files[$0] }.flatMap { write($0, "webp") }
    }

    private func write(_ data: Data, _ type: String) -> String? {
        let name = UUID().uuidString.lowercased() + "." + type
        do {
            try data.write(to: images.appendingPathComponent(name), options: .atomic)
            return name
        } catch {
            return nil
        }
    }

    private func removeUnusedImages(_ names: [String]) {
        let used = Set(snapshot.cards.flatMap(\.imageFiles))
        for name in Set(names).subtracting(used) {
            if let url = imageURL(name) { try? FileManager.default.removeItem(at: url) }
        }
    }

    // MARK: File

    private func load() {
        guard FileManager.default.fileExists(atPath: file.path) else { return }
        do {
            let decoded = CardJson.decode(try CardJson.object(Data(contentsOf: file)))
            snapshot = CardSnapshot(cards: decoded.cards, deleted: decoded.deleted)
        } catch {
            // Il file illeggibile si mette da parte: il prossimo salvataggio non deve sovrascriverlo.
            let copy = folder.appendingPathComponent("cards-illeggibile-\(Card.now()).json")
            try? FileManager.default.moveItem(at: file, to: copy)
            problem = "Non riesco a leggere le tessere salvate. Il file è stato messo da parte; se hai un backup, ripristinalo."
        }
    }

    private func purgeExpired() {
        let limit = Card.now() - Card.trashMs
        deleteForever(Set(trash.filter { $0.trashedAt < limit }.map(\.id)))
    }

    private func modify(_ id: String, _ change: (inout Card) -> Void) {
        update { s in
            guard let i = s.cards.firstIndex(where: { $0.id == id }) else { return }
            change(&s.cards[i])
            s.cards[i].updatedAt = Card.now()
        }
    }

    private func update(_ change: (inout CardSnapshot) -> Void) {
        var next = snapshot
        change(&next)
        // Le cancellate più vecchie di un anno non servono più alla sincronizzazione.
        let horizon = Card.now() - 365 * 24 * 60 * 60 * 1000
        next.deleted = next.deleted.filter { $0.value >= horizon }
        guard next != snapshot else { return }
        snapshot = next
        do {
            try CardJson.encode(next).write(to: file, options: .atomic)
        } catch {
            problem = "Non riesco a salvare le tessere: controlla lo spazio libero sul telefono."
        }
    }
}
