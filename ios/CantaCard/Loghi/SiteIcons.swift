import Foundation
import UIKit

/// Un logo pronto da salvare (PNG, al massimo 256 px).
struct StoreIcon: Equatable {
    var data: Data
    var image: UIImage

    init?(_ data: Data?) {
        guard let data, let image = UIImage(data: data) else { return nil }
        self.data = data
        self.image = image
    }

    func color(preferred: UInt32?) -> UInt32? { image.cgImage.flatMap { IconColors.dominant($0, preferred: preferred) } }
}

/// Loghi scaricati dal sito di ogni negozio, mai da servizi di terzi, e tenuti in cache per dominio come in
/// `SiteIconCache.kt` e `StoreLogos.kt`: 30 giorni, o finché il catalogo non indica un altro logo.
actor SiteIcons {
    static let shared = SiteIcons()
    static let day: TimeInterval = 24 * 60 * 60

    private let folder: URL
    private let defaults = UserDefaults.standard
    private var running: [String: Task<StoreIcon?, Never>] = [:]
    private var active = 0
    private var waiting: [CheckedContinuation<Void, Never>] = []

    init(folder: URL = URL.cachesDirectory.appendingPathComponent("site-icons")) { self.folder = folder }

    /// "Loghi dei negozi" nelle impostazioni: acceso finché non lo si spegne.
    nonisolated static var enabled: Bool { UserDefaults.standard.object(forKey: "loghi") as? Bool ?? true }

    /// Il simbolo del catalogo, la copia in cache o il logo dal sito. Con `refresh` si riscarica comunque.
    func icon(for store: Store, refresh: Bool = false) async -> StoreIcon? {
        if store.symbol != nil { return StoreIcon(StoreSymbols.png(store.symbol)) }
        guard let domain = store.domain, let file = path(domain) else { return nil }
        let copy = cached(store)
        if !refresh {
            if let copy, isFresh(file), sameSource(store) { return copy }
            // Un sito senza logo si riprova dopo una settimana, non a ogni apertura.
            if !Self.enabled || Date.now.timeIntervalSince1970 < defaults.double(forKey: "logo-attesa:" + domain) { return copy }
        }
        if let task = running[domain] { return await task.value ?? copy }
        let task = Task { await download(store, domain, file) }
        running[domain] = task
        let fresh = await task.value
        running[domain] = nil
        return fresh ?? (refresh ? nil : copy)
    }

    /// La copia già scaricata, anche vecchia.
    func cached(_ store: Store) -> StoreIcon? {
        store.domain.flatMap(path).flatMap { StoreIcon(try? Data(contentsOf: $0)) }
    }

    func sameSource(_ store: Store) -> Bool {
        guard let file = store.domain.flatMap(path) else { return false }
        return ((try? String(contentsOf: source(file), encoding: .utf8)) ?? "") == store.icon?.absoluteString ?? ""
    }

    private func isFresh(_ file: URL) -> Bool {
        guard let date = try? file.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate else { return false }
        return abs(date.timeIntervalSinceNow) < 30 * Self.day
    }

    private func source(_ file: URL) -> URL { file.appendingPathExtension("src") }

    private func path(_ domain: String) -> URL? {
        guard domain.wholeMatch(of: /[a-z0-9\-][a-z0-9.\-]{0,252}/) != nil else { return nil }
        return folder.appendingPathComponent(domain + ".png")
    }

    private func download(_ store: Store, _ domain: String, _ file: URL) async -> StoreIcon? {
        await enter()
        defer { leave() }
        let result = await SiteIconFetcher.fetch(domain, icon: store.icon)
        let key = "logo-attesa:" + domain
        guard case .found(let data) = result, let icon = StoreIcon(data) else {
            // Senza rete non è colpa del sito: si riprova appena si può.
            if case .missing = result { defaults.set(Date.now.timeIntervalSince1970 + 7 * Self.day, forKey: key) }
            return nil
        }
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try? data.write(to: file, options: .atomic)
        try? (store.icon?.absoluteString ?? "").write(to: source(file), atomically: true, encoding: .utf8)
        defaults.removeObject(forKey: key)
        return icon
    }

    // Al massimo tre download insieme.
    private func enter() async {
        if active < 3 { active += 1 } else { await withCheckedContinuation { waiting.append($0) } }
    }

    private func leave() {
        if waiting.isEmpty { active -= 1 } else { waiting.removeFirst().resume() }
    }
}

/// Cerca il logo sul sito del negozio, come `SiteIconFetcher.kt`: solo HTTPS, tempi e dimensioni limitati.
enum SiteIconFetcher {
    enum Result { case found(Data), missing, offline }

    private struct Offline: Error {}

    // Intestazione da browser generico, senza dati personali: alcuni siti rifiutano i client sconosciuti.
    private static let agent = "Mozilla/5.0 (iPhone) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile"

    private static let session: URLSession = {
        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = 8
        config.timeoutIntervalForResource = 20
        config.httpAdditionalHeaders = ["User-Agent": agent]
        return URLSession(configuration: config)
    }()

    static func fetch(_ domain: String, icon: URL?) async -> Result {
        do {
            guard let image = try await search(domain, icon), let data = Images.png(image) else { return .missing }
            return .found(data)
        } catch {
            return .offline
        }
    }

    private static func search(_ domain: String, _ icon: URL?) async throws -> CGImage? {
        if let icon, let data = try await get(icon, limit: 1 << 20, accept: "image/*")?.data,
           let logo = Images.decode(data) ?? Svg.parse(data)?.render(),
           max(logo.width, logo.height) >= 32 {
            return Images.fit(Images.squareLogo(logo))
        }
        var tried = Set<URL>()
        var small: CGImage?
        // Alcuni siti rispondono solo su "www.".
        for host in domain.hasPrefix("www.") ? [domain] : [domain, "www." + domain] {
            guard let start = URL(string: "https://\(host)/") else { return nil }
            let page = try await get(start, limit: 256 * 1024, accept: "text/html", truncate: true)
            let base = page?.url ?? start
            let parsed = page.map { SiteIconParser.parsePage(String(decoding: $0.data, as: UTF8.self), base: base) } ?? SiteIconParser.Page()
            var manifest: [SiteIconParser.Candidate] = []
            if let url = parsed.manifest, let file = try await get(url, limit: 128 * 1024, accept: "application/manifest+json,application/json") {
                manifest = SiteIconParser.parseManifest(file.data, base: file.url)
            }
            for url in SiteIconParser.ordered(parsed, manifest: manifest, base: base) where tried.insert(url).inserted {
                if tried.count > 8 { return small.map(Images.enlargeSharp) }
                guard let data = try await get(url, limit: 1 << 20, accept: "image/*")?.data, let image = Images.decode(data) else { continue }
                if min(image.width, image.height) >= 32 { return Images.fit(image) }
                let side = max(image.width, image.height)
                if side >= 12, side > small.map({ max($0.width, $0.height) }) ?? 0 { small = image }
            }
            if page != nil { break }
        }
        return small.map(Images.enlargeSharp)
    }

    /// Oltre il limite il file si scarta, tranne con `truncate`: nelle pagine i `<link>` stanno all'inizio.
    private static func get(_ url: URL, limit: Int, accept: String, truncate: Bool = false) async throws -> (data: Data, url: URL)? {
        guard url.scheme?.lowercased() == "https" else { return nil }
        var request = URLRequest(url: url)
        request.setValue(accept, forHTTPHeaderField: "Accept")
        do {
            let (bytes, response) = try await session.bytes(for: request)
            guard let http = response as? HTTPURLResponse, http.statusCode == 200, let final = http.url,
                  final.scheme?.lowercased() == "https", truncate || http.expectedContentLength <= Int64(limit) else {
                bytes.task.cancel()
                return nil
            }
            var data = Data()
            for try await byte in bytes {
                data.append(byte)
                if data.count >= limit {
                    bytes.task.cancel()
                    return truncate ? (data, final) : nil
                }
            }
            return (data, final)
        } catch let error as URLError where [.notConnectedToInternet, .dataNotAllowed, .internationalRoamingOff].contains(error.code) {
            throw Offline()
        } catch {
            return nil
        }
    }
}

/// Simboli disegnati per CantaCard, per le voci del catalogo senza un sito. Mai emblemi ufficiali.
enum StoreSymbols {
    /// Lo stesso disegno di `symbol_health.xml`: un cuore celeste con una croce bianca.
    private static let drawings = [
        "health": """
        <svg viewBox="0 0 100 100"><path fill="#3591D5" d="M50,90 C20,68 6,52 6,33 C6,19 17,9 30,9 C39,9 46,14 50,21 \
        C54,14 61,9 70,9 C83,9 94,19 94,33 C94,52 80,68 50,90 Z"/><path fill="#FFFFFF" d="M44,30 A4,4 0 0,1 48,26 H52 \
        A4,4 0 0,1 56,30 V36 H62 A4,4 0 0,1 66,40 V44 A4,4 0 0,1 62,48 H56 V54 A4,4 0 0,1 52,58 H48 A4,4 0 0,1 44,54 \
        V48 H38 A4,4 0 0,1 34,44 V40 A4,4 0 0,1 38,36 H44 Z"/></svg>
        """,
    ]

    static func png(_ name: String?) -> Data? {
        guard let name, let drawing = drawings[name] else { return nil }
        return Svg.parse(Data(drawing.utf8))?.render(side: Images.iconSide).flatMap(Images.png)
    }
}

/// Tiene aggiornati i loghi delle tessere, come `SiteIconRefresher.kt`: al massimo una volta alla settimana per
/// negozio e solo dove il logo viene dal sito o manca. Foto e immagini scelte a mano non si toccano.
@MainActor
enum IconRefresher {
    /// All'apertura di una tessera.
    static func cardShown(_ id: String, _ cards: CardStore) async {
        let catalog = await Catalog.ready()
        guard let card = cards.find(id), let store = catalog.find(card.storeId) else { return }
        await refresh(store, cards)
    }

    /// Loghi che mancano ancora (tessere aggiunte senza rete o prima che l'app li scaricasse).
    static func fillMissing(_ cards: CardStore) async {
        let catalog = await Catalog.ready()
        let ids = Set(cards.cards.filter { $0.image == nil && !$0.archived }.compactMap(\.storeId))
        await withTaskGroup(of: Void.self) { group in
            for store in ids.compactMap(catalog.find) { group.addTask { await refresh(store, cards) } }
        }
    }

    /// Logo appena scaricato: per una settimana non si ricontrolla.
    static func done(_ store: Store) {
        guard let key = store.domain ?? store.symbol else { return }
        UserDefaults.standard.set(Date.now.timeIntervalSince1970 + 7 * SiteIcons.day, forKey: "logo-prossimo:" + key)
        UserDefaults.standard.set(store.icon?.absoluteString ?? "", forKey: "logo-origine:" + key)
    }

    private static func refresh(_ store: Store, _ cards: CardStore) async {
        guard let key = store.domain ?? store.symbol, SiteIcons.enabled || store.symbol != nil else { return }
        let targets = cards.cards.filter { $0.storeId == store.id && ($0.image == nil || $0.siteIcon) }
        if targets.isEmpty { return }
        let defaults = UserDefaults.standard, now = Date.now.timeIntervalSince1970
        let dueKey = "logo-prossimo:" + key, sourceKey = "logo-origine:" + key
        let source = store.icon?.absoluteString ?? ""
        let next = defaults.double(forKey: dueKey)
        // Appena scelto il negozio il logo è già in cache: una tessera nuova non aspetta la settimana.
        let missing = targets.contains { $0.image == nil }
        let newLogo = defaults.string(forKey: sourceKey) ?? "" != source
        let due = now >= next || next - now > 7 * SiteIcons.day
        if !due && !newLogo {
            guard missing, let copy = await SiteIcons.shared.icon(for: store) else { return }
            for card in targets where card.image == nil { cards.replaceSiteIcon(card, copy, store) }
            return
        }
        let icon = await SiteIcons.shared.icon(for: store, refresh: true)
        guard let icon else {
            // Sito senza logo: si riprova domani. Rete assente: tra poco.
            let siteFailed = defaults.double(forKey: "logo-attesa:" + key) > now
            defaults.set(now + (siteFailed ? SiteIcons.day : 600), forKey: dueKey)
            if siteFailed { defaults.set(source, forKey: sourceKey) }
            return
        }
        done(store)
        for card in targets { cards.replaceSiteIcon(card, icon, store) }
    }
}
