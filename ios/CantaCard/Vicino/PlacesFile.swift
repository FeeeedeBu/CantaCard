import Foundation

/// Il file dei punti vendita, scaricato solo con le tessere vicine attive e ricontrollato ogni due settimane,
/// come `StorePlacesRepository.kt`. Senza rete si usa la copia salvata.
actor PlacesFile {
    private static let address = URL(string: "https://raw.githubusercontent.com/LoLler111/CantaCard/main/places/places.txt")!
    private static let lastCheck = "negozi-controllati"

    private let file: URL
    private var cached: StorePlaces?
    private var running: Task<Bool, Never>?

    init(folder: URL) { file = folder.appendingPathComponent("places.txt") }

    func load() -> StorePlaces? {
        if cached == nil, let data = try? Data(contentsOf: file) {
            cached = StorePlaces(data)
            cached?.keys = Catalog.bundled.placeKeys
        }
        return cached
    }

    /// `false` se serviva scaricarlo e non ci si è riusciti.
    func refresh(force: Bool = false) async -> Bool {
        let last = UserDefaults.standard.double(forKey: Self.lastCheck)
        let age = Date.now.timeIntervalSince1970 - last
        if !force, load() != nil, age >= 0, age < 14 * SiteIcons.day { return true }
        if let running { return await running.value }
        let task = Task { await download() }
        running = task
        let done = await task.value
        running = nil
        return done
    }

    func delete() {
        try? FileManager.default.removeItem(at: file)
        cached = nil
        UserDefaults.standard.removeObject(forKey: Self.lastCheck)
    }

    private func download() async -> Bool {
        var request = URLRequest(url: Self.address, cachePolicy: .reloadIgnoringLocalCacheData)
        request.timeoutInterval = 30
        guard let (data, response) = try? await URLSession.shared.data(for: request),
              (response as? HTTPURLResponse)?.statusCode == 200, data.count < 8 << 20,
              var places = StorePlaces(data), places.count >= 1_000 else { return false }
        UserDefaults.standard.set(Date.now.timeIntervalSince1970, forKey: Self.lastCheck)
        if let current = load(), current.version > places.version { return true }
        places.keys = Catalog.bundled.placeKeys
        cached = places
        do {
            try FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
            try data.write(to: file, options: .atomic)
            var url = file, values = URLResourceValues()
            // Si riscarica quando serve: non occupa spazio nel backup del telefono.
            values.isExcludedFromBackup = true
            try url.setResourceValues(values)
        } catch {
            return false
        }
        return true
    }
}
