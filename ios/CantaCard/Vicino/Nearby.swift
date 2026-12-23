import CoreLocation
import Observation

/// Tessere vicine, come `Nearby.kt`. La posizione si legge solo con la lista o una tessera aperte, mai in
/// background, e non esce dal telefono.
@MainActor @Observable
final class Nearby: NSObject {
    enum Permission { case notAsked, denied, approximate, precise }

    /// Id delle tessere della riga "Qui vicino", dalla più vicina.
    private(set) var row: [String] = []
    /// Nella riga solo per un luogo imparato: si possono nascondere.
    private(set) var hideable: Set<String> = []
    private(set) var permission = Permission.notAsked
    private(set) var storesOn: Bool
    private(set) var learnedOn: Bool
    private(set) var downloading = false
    private(set) var downloadFailed = false
    private(set) var storeCount = 0
    private(set) var storeVersion = 0

    private var catalog: Catalog?

    @ObservationIgnored private let manager = CLLocationManager()
    @ObservationIgnored private let cards: CardStore
    @ObservationIgnored private let places: PlacesFile
    @ObservationIgnored private var listOpen = false
    @ObservationIgnored private var following = false
    @ObservationIgnored private var learning: String?
    @ObservationIgnored private var shown: Fix?
    @ObservationIgnored private var followLimit: Task<Void, Never>?
    @ObservationIgnored private var learnLimit: Task<Void, Never>?

    init(cards: CardStore) {
        self.cards = cards
        places = PlacesFile(folder: cards.folder)
        let defaults = UserDefaults.standard
        storesOn = defaults.object(forKey: "vicine-negozi") as? Bool ?? true
        learnedOn = defaults.bool(forKey: "vicine-luoghi")
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyNearestTenMeters
        manager.distanceFilter = 25
        readPermission()
        Task { catalog = await Catalog.ready() }
    }

    /// Al posto della riga, finché non si è mai risposto alla richiesta di posizione.
    var showsInvite: Bool {
        guard storesOn, permission == .notAsked, let catalog else { return false }
        return NearbyQuery.storesCanHelp(cards.cards, catalog)
    }

    func askPermission() { manager.requestWhenInUseAuthorization() }

    func setStores(_ on: Bool) {
        storesOn = on
        UserDefaults.standard.set(on, forKey: "vicine-negozi")
        if on {
            if permission == .notAsked { askPermission() } else { retryDownload() }
        } else {
            storeCount = 0
            Task { await places.delete() }
        }
        clear()
    }

    func setLearned(_ on: Bool) {
        learnedOn = on
        UserDefaults.standard.set(on, forKey: "vicine-luoghi")
        if on && permission == .notAsked { askPermission() }
        clear()
    }

    /// Dalle impostazioni: stato del file, e download se manca.
    func loadStatus() async {
        guard storesOn, permission == .precise else { return }
        await refreshPlaces(force: false)
    }

    func retryDownload() {
        guard storesOn, permission == .precise else { return }
        Task { await refreshPlaces(force: true) }
    }

    private func refreshPlaces(force: Bool) async {
        downloading = true
        downloadFailed = await !places.refresh(force: force)
        downloading = false
        let loaded = await places.load()
        storeCount = loaded?.count ?? 0
        storeVersion = loaded?.version ?? 0
    }

    private func clear() {
        row = []
        hideable = []
        shown = nil
    }

    // MARK: Lista

    func listOpened() {
        listOpen = true
        guard storesOn || learnedOn, permission == .precise else { clear(); return }
        // Una riga calcolata tempo fa, forse altrove, non deve comparire nemmeno per un istante.
        shown = nil
        if let last = recent(maxAccuracy: 200) { Task { await show(last) } } else { clear() }
        if storesOn {
            Task {
                await refreshPlaces(force: false)
                // Al primo uso il file arriva dopo la posizione.
                if listOpen, let fix = shown { await show(fix) }
            }
        }
        following = true
        manager.startUpdatingLocation()
        // GPS mai acceso a lungo, anche con la lista lasciata sullo schermo.
        followLimit?.cancel()
        followLimit = Task {
            try? await Task.sleep(for: .seconds(180))
            if !Task.isCancelled { stopFollowing() }
        }
    }

    func listClosed() {
        listOpen = false
        stopFollowing()
    }

    private func stopFollowing() {
        followLimit?.cancel()
        following = false
        stopIfIdle()
    }

    private func stopIfIdle() {
        if !following && learning == nil { manager.stopUpdatingLocation() }
    }

    private func show(_ fix: Fix) async {
        shown = fix
        let stores = storesOn ? await places.load() : nil
        guard listOpen, shown == fix else { return }
        let current = cards.cards
        let ids = NearbyQuery.near(current, fix, stores: stores, today: LearnedPlaces.today(), learned: learnedOn)
        row = ids
        hideable = Set(current.filter { ids.contains($0.id) && !NearbyQuery.nearStore($0, fix, stores) }.map(\.id))
    }

    /// "Non mostrarla qui".
    func hideHere(_ id: String) {
        guard let fix = shown else { return }
        row.removeAll { $0 == id }
        hideable.remove(id)
        cards.changePlaces(id) { LearnedPlaces.hide($0, fix.lat, fix.lon, radius: NearbyQuery.radius(fix), today: LearnedPlaces.today()) }
    }

    // MARK: Luoghi imparati

    func cardShown(_ id: String) {
        guard learnedOn, permission == .precise else { return }
        if let fix = recent(maxAccuracy: 100) { Task { await learn(id, fix) }; return }
        learning = id
        manager.startUpdatingLocation()
        learnLimit?.cancel()
        learnLimit = Task {
            try? await Task.sleep(for: .seconds(20))
            if !Task.isCancelled { cardClosed() }
        }
    }

    func cardClosed() {
        learnLimit?.cancel()
        learning = nil
        stopIfIdle()
    }

    private func learn(_ id: String, _ fix: Fix) async {
        let stores = storesOn ? await places.load() : nil
        guard let card = cards.find(id), NearbyQuery.shouldLearn(card, fix, stores) else { return }
        cards.changePlaces(id) { LearnedPlaces.record($0, fix.lat, fix.lon, today: LearnedPlaces.today()) }
    }

    // MARK: Posizione

    private func recent(maxAccuracy: Double) -> Fix? {
        guard let location = manager.location, abs(location.timestamp.timeIntervalSinceNow) < 120,
              let fix = Self.fix(location), fix.accuracy <= maxAccuracy else { return nil }
        return fix
    }

    private static func fix(_ location: CLLocation) -> Fix? {
        guard location.horizontalAccuracy >= 0 else { return nil }
        return Fix(lat: location.coordinate.latitude, lon: location.coordinate.longitude, accuracy: location.horizontalAccuracy)
    }

    private func readPermission() {
        switch manager.authorizationStatus {
        case .notDetermined: permission = .notAsked
        case .authorizedAlways, .authorizedWhenInUse:
            permission = manager.accuracyAuthorization == .fullAccuracy ? .precise : .approximate
        default: permission = .denied
        }
    }

    private func received(_ location: CLLocation) {
        guard abs(location.timestamp.timeIntervalSinceNow) < 120, let fix = Self.fix(location) else { return }
        if following, fix.accuracy <= 200, NearbyQuery.shouldUpdate(shown, fix) { Task { await show(fix) } }
        if let id = learning, fix.accuracy <= 100 {
            cardClosed()
            Task { await learn(id, fix) }
        }
    }

    private func permissionChanged() {
        let before = permission
        readPermission()
        if before != permission, listOpen { listOpened() }
        if before != permission, !listOpen { Task { await loadStatus() } }
    }
}

extension Nearby: CLLocationManagerDelegate {
    // Le chiamate arrivano sul thread in cui è stato creato il manager, quello principale.
    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let last = locations.last else { return }
        MainActor.assumeIsolated { received(last) }
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        MainActor.assumeIsolated { permissionChanged() }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}
}
