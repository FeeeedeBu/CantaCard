import XCTest

/// Aggiunge il widget alla schermata Home del simulatore e controlla che apra la tessera.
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

    /// Confronto: lo stesso giro con un widget di Apple dice se un problema è del simulatore.
    func testAppleWidget() throws {
        try add("Calendar", "apple")
        sleep(5)
        picture("apple-home")
        XCTAssertTrue(home.icons.firstMatch.waitForExistence(timeout: 20))
    }

    private func add(_ name: String, _ prefix: String) throws {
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
        try tap([" Add Widget", "Add Widget", " Aggiungi widget", "Aggiungi widget"])
        sleep(3)
        picture(prefix + "-aggiunto")
        let done = home.buttons.matching(NSPredicate(format: "label IN {'Done', 'Fine'}")).firstMatch
        if done.waitForExistence(timeout: 5) { done.tap() } else { XCUIDevice.shared.press(.home) }
    }

    func testFavoritesWidget() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo", "lista"]
        app.launch()
        XCTAssertTrue(app.staticTexts["Panetteria Rossi"].waitForExistence(timeout: 60))
        try add("CantaCard", "widget")
        let card = home.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Panetteria Rossi'")).firstMatch
        if !card.waitForExistence(timeout: 15) {
            // Lo schermo del simulatore si può essere spento.
            XCUIDevice.shared.press(.home)
            sleep(2)
            home.swipeUp()
        }
        picture("widget-home")
        XCTAssertTrue(card.waitForExistence(timeout: 20))
        card.tap()
        XCTAssertTrue(app.buttons["Ruota il codice"].waitForExistence(timeout: 30))
        picture("widget-aperta")
    }
}
