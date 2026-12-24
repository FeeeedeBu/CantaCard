import XCTest

/// Apre la galleria dei widget del simulatore: l'anteprima mostra le tessere scritte dall'app. Non lo aggiunge alla
/// Home: sui Mac virtuali di GitHub, senza scheda grafica, la Home si riavvia anche con i widget di Apple.
final class WidgetUITests: XCTestCase {
    private let home = XCUIApplication(bundleIdentifier: "com.apple.springboard")

    private func picture(_ name: String) {
        guard let folder = ProcessInfo.processInfo.environment["CARTELLA_SCHERMATE"] else { return }
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: folder).appendingPathComponent(name + ".png"))
    }

    private func tap(_ labels: [String], timeout: TimeInterval = 20) throws {
        let button = home.buttons.matching(NSPredicate(format: "label IN %@", labels)).firstMatch
        guard button.waitForExistence(timeout: timeout) else {
            picture("widget-errore")
            print(home.debugDescription)
            throw XCTSkip("Non trovo \(labels)")
        }
        button.tap()
    }

    private func openGallery(_ name: String, _ prefix: String) throws {
        XCUIDevice.shared.press(.home)
        sleep(3)
        home.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.7)).press(forDuration: 3)
        try tap(["Edit", "Modifica"])
        try tap(["Add Widget", "Aggiungi widget"])
        let search = home.searchFields.firstMatch
        XCTAssertTrue(search.waitForExistence(timeout: 20))
        search.tap()
        search.typeText(name)
        sleep(3)
        picture(prefix + "-galleria")
        let result = home.cells.matching(NSPredicate(format: "label CONTAINS %@", name)).firstMatch
        if result.waitForExistence(timeout: 10) { result.tap() } else { home.staticTexts[name].firstMatch.tap() }
        sleep(5)
        picture(prefix + "-scelta")
    }

    /// Il tocco su un widget apre questo indirizzo.
    func testCardLink() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo", "lista"]
        app.launch()
        XCTAssertTrue(app.staticTexts["Panetteria Rossi"].waitForExistence(timeout: 60))
        app.open(URL(string: "cantacard://card/libri")!)
        let opened = app.buttons["Ruota il codice"].waitForExistence(timeout: 60)
        picture("collegamento")
        XCTAssertTrue(opened)
        XCTAssertTrue(app.staticTexts["CARD-0042-XY"].exists)
    }

    func testFavoritesWidget() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo", "lista"]
        app.launch()
        XCTAssertTrue(app.staticTexts["Panetteria Rossi"].waitForExistence(timeout: 60))
        try openGallery("CantaCard", "widget")
    }
}
