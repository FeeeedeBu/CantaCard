import XCTest
@testable import CantaCard

final class NearbyTests: XCTestCase {
    private let here = Fix(lat: 45, lon: 9, accuracy: 20)

    private func card(_ id: String, store: String? = nil, used: Int64 = 0) -> Card {
        var card = Card(id: id, name: id, number: "1", formatName: "ITF", color: 0)
        card.storeId = store
        card.lastUsed = used
        return card
    }

    func testPlacesFile() throws {
        var places = try XCTUnwrap(StorePlaces(Data("# cantacard-places 1 20261223\nuno 45.00100 9.00000\n# nota\nrotta 4\nuno x 9\npharmacy 45 9.001\ndue 95 9\n".utf8)))
        XCTAssertEqual([places.version, places.count], [20_261_223, 2])
        XCTAssertEqual(try XCTUnwrap(places.nearest("uno", 45, 9)), 110, accuracy: 2)
        XCTAssertNil(places.nearest("uno", 45.1, 9))
        XCTAssertNil(places.nearest("sanitaria", 45, 9))
        places.keys = ["sanitaria": "pharmacy"]
        XCTAssertEqual(try XCTUnwrap(places.nearest("sanitaria", 45, 9)), 79, accuracy: 2)
        XCTAssertNil(StorePlaces(Data("# cantacard-places 2 20261223\nuno 45 9".utf8)))
        XCTAssertNil(StorePlaces(Data("<html>".utf8)))
    }

    func testRow() throws {
        let places = try XCTUnwrap(StorePlaces(Data("# cantacard-places 1 1\nvicino 45.0002 9\nmedio 45.0009 9\nlontano 45.004 9\n".utf8)))
        var archived = card("arch", store: "vicino")
        archived.archived = true
        var favorite = card("pref", store: "vicino")
        favorite.favorite = true
        var learned = card("imparata")
        learned.places = [CardPlace(lat: 45.0009, lon: 9, visits: 2, lastDay: 99)]
        let cards = [card("medio", store: "medio", used: 9), card("a", store: "vicino", used: 1), card("b", store: "vicino", used: 5),
                     favorite, archived, learned, card("lontano", store: "lontano"), card("altro")]
        XCTAssertEqual(NearbyQuery.near(cards, here, stores: places, today: 100, learned: true), ["pref", "b", "a", "medio", "imparata"])
        XCTAssertEqual(NearbyQuery.near(cards, here, stores: nil, today: 100, learned: true), ["imparata"])
        XCTAssertEqual(NearbyQuery.near(cards, here, stores: places, today: 600, learned: true).contains("imparata"), false)
        XCTAssertFalse(NearbyQuery.nearStore(learned, here, places))
        XCTAssertFalse(NearbyQuery.shouldLearn(cards[1], here, places))
        XCTAssertTrue(NearbyQuery.shouldLearn(learned, here, places))
    }

    func testRowUpdates() {
        XCTAssertTrue(NearbyQuery.shouldUpdate(nil, here))
        XCTAssertFalse(NearbyQuery.shouldUpdate(here, Fix(lat: 45.0002, lon: 9, accuracy: 10)))
        XCTAssertTrue(NearbyQuery.shouldUpdate(here, Fix(lat: 45.001, lon: 9, accuracy: 10)))
        XCTAssertTrue(NearbyQuery.shouldUpdate(Fix(lat: 45, lon: 9, accuracy: 200), here))
    }

    func testLearnedPlaces() throws {
        let first = try XCTUnwrap(LearnedPlaces.record([], 45.00012, 9.00031, today: 10))
        XCTAssertEqual(first, [CardPlace(lat: 45, lon: 9.0005, visits: 1, lastDay: 10)])
        XCTAssertNil(LearnedPlaces.record(first, 45.0002, 9.0004, today: 10))
        XCTAssertNil(LearnedPlaces.nearest(first, 45, 9, 10))
        let second = try XCTUnwrap(LearnedPlaces.record(first, 45.0002, 9.0004, today: 11))
        XCTAssertEqual(second.first?.visits, 2)
        XCTAssertNotNil(LearnedPlaces.nearest(second, 45, 9, 11))
        XCTAssertNil(LearnedPlaces.nearest(second, 45, 9, 500))
        let hidden = try XCTUnwrap(LearnedPlaces.hide(second, 45, 9, radius: 150, today: 12))
        XCTAssertNil(LearnedPlaces.nearest(hidden, 45, 9, 12))
        XCTAssertEqual(LearnedPlaces.record(hidden, 45, 9, today: 13)?.first?.visits, 2)
        XCTAssertNil(LearnedPlaces.hide(hidden, 45, 9, radius: 150, today: 12))
        var many = hidden
        for i in 1...8 { many = LearnedPlaces.record(many, 46 + Double(i), 9, today: 20) ?? many }
        XCTAssertEqual(many.count, 6)
        XCTAssertTrue(many.contains { $0.hidden })
    }

    // MARK: Widget

    func testProfileGroups() {
        let profile = Data([0x30, 0x82]) + Data("""
        <?xml version="1.0" encoding="UTF-8"?><plist version="1.0"><dict><key>Entitlements</key><dict>\
        <key>com.apple.security.application-groups</key><array><string>group.prova.cantacard.TEAM</string></array></dict></dict></plist>
        """.utf8) + Data([1, 2, 3])
        XCTAssertEqual(SharedFolder.groups(inProfile: profile), ["group.prova.cantacard.TEAM"])
        XCTAssertEqual(SharedFolder.groups(inProfile: Data("niente".utf8)), [])
    }

    @MainActor func testWidgetExport() throws {
        XCTAssertNotNil(SharedFolder.url, "manca il gruppo condiviso")
        let folder = URL.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: folder) }
        let store = CardStore(folder: folder)
        let drawing = Svg.parse(Data("<svg viewBox='0 0 9 9'><rect width='9' height='9' fill='red'/></svg>".utf8))?.render(side: 64)
        store.save(card("a", used: 5), icon: StoreIcon(drawing.flatMap(Images.png)))
        var favorite = card("b")
        favorite.favorite = true
        store.save(favorite)
        var archived = card("c")
        archived.archived = true
        store.save(archived)
        WidgetExport.run(store)
        let saved = try XCTUnwrap(SharedFolder.load())
        XCTAssertEqual(saved.map(\.id), ["b", "a"])
        let image = try XCTUnwrap(saved[1].image.flatMap(SharedFolder.imageURL))
        XCTAssertNotNil(UIImage(contentsOfFile: image.path))
        store.moveToTrash("a")
        WidgetExport.run(store)
        XCTAssertFalse(FileManager.default.fileExists(atPath: image.path))
    }
}
