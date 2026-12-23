import XCTest
@testable import CantaCard

final class DataTests: XCTestCase {
    private func compat(_ name: String) throws -> Data {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "compat/\(name)", withExtension: "json"))
        return try Data(contentsOf: url)
    }

    private func card(_ id: String, _ number: String, updated: Int64 = 0) -> Card {
        var card = Card(id: id, name: id, number: number, formatName: "CODE_128", color: 0xFF112233)
        card.updatedAt = updated
        return card
    }

    func testReadsEveryAndroidVersion() throws {
        let files = try XCTUnwrap(Bundle(for: Self.self).urls(forResourcesWithExtension: "json", subdirectory: "compat"))
        XCTAssertGreaterThanOrEqual(files.count, 10)
        for file in files {
            let decoded = CardJson.decode(try CardJson.object(Data(contentsOf: file)))
            XCTAssertFalse(decoded.cards.isEmpty, file.lastPathComponent)
            // Riscritte e rilette restano uguali: niente si perde passando dall'iPhone.
            let again = CardJson.decode(try CardJson.object(CardJson.encode(CardSnapshot(cards: decoded.cards, deleted: decoded.deleted))))
            XCTAssertEqual(again.cards, decoded.cards, file.lastPathComponent)
            XCTAssertEqual(again.deleted, decoded.deleted, file.lastPathComponent)
        }
    }

    func testAndroidBackupFields() throws {
        let card = try XCTUnwrap(BackupFormat.decode(compat("v0.2.0-backup")).cards.first)
        XCTAssertEqual(card.name, "Esselunga Fidaty")
        XCTAssertEqual(card.number, "0412345678901")
        XCTAssertEqual(card.format, .EAN_13)
        XCTAssertEqual(card.color, 0xFF0A5BA8)
        XCTAssertEqual(card.expiry, "2027-03-31")
        XCTAssertEqual(card.labels, ["Spesa", "Famiglia"])
        XCTAssertEqual(card.rank, 1.5)
        XCTAssertTrue(card.favorite)
    }

    func testBrokenRecordsAreSkipped() throws {
        let json = #"{"formatVersion":9,"cards":[{"id":"a","number":"1","format":"NUOVO","boh":1},{"id":"b"},7,{"id":"a","number":"2","format":"ITF"}]}"#
        let content = try BackupFormat.decode(Data(json.utf8))
        XCTAssertEqual(content.cards.map(\.formatName), ["NUOVO"])
        XCTAssertEqual(content.skipped, 3)
        XCTAssertTrue(content.isNewer)
        XCTAssertThrowsError(try BackupFormat.decode(Data("[]".utf8)))
        XCTAssertThrowsError(try BackupFormat.decode(Data("{}".utf8)))
    }

    func testZipRoundTrip() throws {
        let images = ["images/a.webp": Data([1, 2, 3]), "images/a-back.webp": Data(repeating: 9, count: 5000)]
        let zip = BackupZip.write(json: Data("{}".utf8), images: images)
        let read = try XCTUnwrap(BackupZip.read(zip))
        XCTAssertEqual(read.json, Data("{}".utf8))
        XCTAssertEqual(read.images, images)
        XCTAssertNil(BackupZip.read(Data("non è uno zip".utf8)))
        XCTAssertNil(BackupZip.read(zip.dropLast(30)))
    }

    /// Zip scritto da `ZipOutputStream` di Java (compresso, dimensioni dopo i dati) come nell'app Android.
    func testReadsAndroidZip() throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "backup-android", withExtension: "zip"))
        let zip = try XCTUnwrap(BackupZip.read(Data(contentsOf: url)))
        XCTAssertEqual(try BackupFormat.decode(zip.json).cards.first?.name, "Esselunga Fidaty")
        XCTAssertEqual(zip.images.count, 1)
    }

    func testRestoreAdd() {
        var trashed = card("t", "9")
        trashed.trashedAt = 5
        let current = CardSnapshot(cards: [card("a", "1", updated: 10), card("b", "2", updated: 10), trashed], deleted: ["d": 3])
        let incoming = [card("a", "11", updated: 20), card("b", "22", updated: 5), card("c", "2"), card("d", "4"), card("t", "9")]
        let result = BackupMerge.apply(current, incoming: incoming, mode: .add, now: 100)
        XCTAssertEqual(result.snapshot.cards.map(\.id), ["a", "b", "d", "t"])
        XCTAssertEqual(result.snapshot.cards.map(\.number), ["11", "2", "4", "9"])
        XCTAssertEqual([result.added, result.updated, result.duplicates], [2, 1, 2])
        XCTAssertEqual(result.snapshot.cards[2].updatedAt, 100)
        XCTAssertFalse(result.snapshot.cards[3].trashed)
        XCTAssertTrue(result.snapshot.deleted.isEmpty)
    }

    func testRestoreReplace() {
        let result = BackupMerge.apply(CardSnapshot(cards: [card("a", "1")]), incoming: [card("b", "2")], mode: .replace, now: 100)
        XCTAssertEqual(result.snapshot.cards.map(\.id), ["b"])
        XCTAssertEqual(result.snapshot.deleted, ["a": 100])
    }

    func testCatalog() {
        XCTAssertGreaterThan(Catalog.bundled.stores.count, 200)
        XCTAssertEqual(Catalog.bundled.search("acqua e sapone").first?.name, "Acqua & Sapone")
        XCTAssertEqual(Catalog.bundled.search("fidaty").first?.id, "esselunga")
    }

    func testQuery() {
        var upc = card("Coop", "036000291452")
        upc.formatName = "UPC_A"
        XCTAssertNotNil(CardQuery.findDuplicate([upc], number: "0036000291452", format: .EAN_13, storeId: nil, name: "coop", excluding: nil))
        XCTAssertEqual(CardQuery.filter([card("Caffè", "1")], query: "caffe").count, 1)
        XCTAssertEqual(CardInput.guessFormat("4006381333931"), .EAN_13)
        XCTAssertNil(Card.parseDate("2027-02-30"))
    }

    @MainActor func testStoreSavesAndReloads() throws {
        let folder = URL.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: folder) }
        let store = CardStore(folder: folder)
        let content = BackupFormat.Content(formatVersion: 1, cards: [{ var c = card("a", "1"); c.image = "images/a.webp"; return c }()], skipped: 0)
        _ = store.restore(content, images: ["images/a.webp": Data([7])], mode: .add)
        store.moveToTrash("a")
        XCTAssertTrue(store.cards.isEmpty)

        let again = CardStore(folder: folder)
        XCTAssertEqual(again.trash.map(\.id), ["a"])
        again.restoreFromTrash("a")
        XCTAssertEqual(BackupZip.read(try again.exportBackup())?.images, ["images/a.webp": Data([7])])
        again.moveToTrash("a")
        again.deleteForever(["a"])
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: folder.appendingPathComponent("images").path), [])

        try Data("rovinato".utf8).write(to: folder.appendingPathComponent("cards.json"))
        XCTAssertNotNil(CardStore(folder: folder).problem)
        XCTAssertTrue(try FileManager.default.contentsOfDirectory(atPath: folder.path).contains { $0.hasPrefix("cards-illeggibile") })
    }
}
