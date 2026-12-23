import XCTest
@testable import CantaCard

/// Solo disegni inventati, mai loghi veri.
final class LogoTests: XCTestCase {
    private let base = URL(string: "https://negozio.example/it/")!

    func testPageIcons() {
        let page = SiteIconParser.parsePage("""
        <LINK rel="shortcut icon" href='/a.png?x=1&amp;y=2' sizes="16x16"><link rel=icon href=b.png sizes="32x32 192x192">
        <link rel="icon" href="c.svg"><link rel="icon" type="image/svg+xml" href="d"><link rel="icon" href="http://negozio.example/e.png">
        <link rel="apple-touch-icon" href="//cdn.example/f.png"><link rel="manifest" href="/m.json">
        """, base: base)
        XCTAssertEqual(page.manifest?.absoluteString, "https://negozio.example/m.json")
        XCTAssertEqual(page.icons.map(\.url.absoluteString), ["https://negozio.example/it/b.png", "https://negozio.example/a.png?x=1&y=2"])
        XCTAssertEqual(page.appleTouch, [.init(url: URL(string: "https://cdn.example/f.png")!, size: 180)])
        let manifest = SiteIconParser.parseManifest(Data(#"{"icons":[{"src":"p.png","sizes":"1024x1024"},{"src":"q.png","sizes":"512x512"},{"src":"r.png","purpose":"monochrome"}]}"#.utf8), base: base)
        XCTAssertEqual(manifest.map(\.size), [512, 1024])
        XCTAssertEqual(SiteIconParser.ordered(page, manifest: manifest, base: base).map(\.lastPathComponent), ["q.png", "p.png", "f.png", "b.png", "a.png", "favicon.ico"])
        XCTAssertEqual(SiteIconParser.parseManifest(Data("boh".utf8), base: base), [])
    }

    private func draw(_ body: String, box: String = "0 0 100 100") throws -> PixelBuffer {
        let svg = try XCTUnwrap(Svg.parse(Data("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"\(box)\">\(body)</svg>".utf8)))
        return try XCTUnwrap(PixelBuffer(XCTUnwrap(svg.render(side: 100))))
    }

    private func check(_ pixels: PixelBuffer, _ x: Int, _ y: Int, _ color: UInt32, line: UInt = #line) {
        XCTAssertEqual(String(pixels.argb(x, y), radix: 16), String(color, radix: 16), line: line)
    }

    func testSvgShapes() throws {
        let shapes = try draw("""
        <style>.a{fill:#f00}#b{fill:rgb(0,0,255)}</style><rect class="a" width="20" height="10"/>
        <g transform="translate(50 50) scale(2)"><circle id="b" r="10"/></g><path fill="lime" d="M80 80h20v20h-20zM85 85v10h10v-10z" fill-rule="evenodd"/>
        """)
        check(shapes, 5, 5, 0xFFFF0000) // l'origine è in alto a sinistra
        check(shapes, 5, 95, 0)
        check(shapes, 65, 50, 0xFF0000FF)
        check(shapes, 82, 82, 0xFF00FF00)
        check(shapes, 90, 90, 0)
    }

    func testSvgPaths() throws {
        // Numeri attaccati, archi con i flag attaccati, curve riflesse.
        let arc = try draw(##"<path fill="#123456" d="M10,50a40,40 0 1180,0a40,40 0 11-80,0z"/>"##)
        check(arc, 50, 15, 0xFF123456)
        check(arc, 50, 85, 0xFF123456)
        check(arc, 14, 14, 0)
        let curves = try draw(#"<path d="M0 50C0 0 50 0 50 50S100 100 100 50V0H0z"/>"#)
        check(curves, 75, 60, 0xFF000000)
        check(curves, 25, 30, 0)
        let line = try draw(#"<line x1="0" y1="50" x2="100" y2="50" stroke="red" stroke-width="10"/>"#)
        check(line, 50, 52, 0xFFFF0000)
        check(line, 50, 60, 0)
    }

    func testUnsupportedSvgHasNoLogo() {
        for body in ["<text>Ciao</text><rect width='9' height='9'/>", "<rect width='9' height='9' fill='url(#g)'/>",
                     "<rect width='9' height='9' mask='url(#m)'/>", "<use href='#x'/>", "<g/>", "<rect width='9'"] {
            XCTAssertNil(Svg.parse(Data("<svg viewBox='0 0 10 10'>\(body)</svg>".utf8)), body)
        }
        XCTAssertNil(Svg.parse(Data("PNG".utf8)))
        XCTAssertNil(Svg.parse(Data(repeating: 60, count: Svg.maxBytes + 1)))
    }

    func testColors() {
        let red: UInt32 = 0xFFE0001A, blue: UInt32 = 0xFF0050AA, white: UInt32 = 0xFFFFFFFF
        let pixels = [UInt32](repeating: white, count: 50) + [UInt32](repeating: red, count: 30) + [UInt32](repeating: blue, count: 12)
        XCTAssertEqual(IconColors.dominant(pixels), red)
        XCTAssertEqual(IconColors.dominant(pixels, preferred: 0xFF0055B0), 0xFF0055B0)
        XCTAssertEqual(IconColors.dominant(pixels, preferred: 0xFF00AA33), red)
        XCTAssertNil(IconColors.dominant([UInt32](repeating: white, count: 100) + [red]))
        XCTAssertNil(IconColors.dominant([0, 0x10FF0000]))
    }

    func testWideLogoBecomesSquareIcon() throws {
        let svg = try XCTUnwrap(Svg.parse(Data("<svg viewBox='0 0 100 100'><rect x='10' y='40' width='80' height='20' fill='red'/></svg>".utf8)))
        let icon = Images.fit(Images.squareLogo(try XCTUnwrap(svg.render())))
        XCTAssertEqual([icon.width, icon.height], [256, 256])
        let pixels = try XCTUnwrap(PixelBuffer(icon))
        XCTAssertEqual(pixels.alpha(128, 20), 0)
        XCTAssertEqual(pixels.argb(3, 128), 0xFFFF0000)
        XCTAssertEqual(Images.decode(try XCTUnwrap(Images.png(icon)))?.width, 256)
    }

    func testCatalogFields() throws {
        let catalog = Catalog.bundled
        let health = try XCTUnwrap(catalog.find("tesserasanitaria"))
        XCTAssertNotNil(StoreIcon(StoreSymbols.png(health.symbol)))
        XCTAssertEqual(catalog.placeKeys["tesserasanitaria"], "pharmacy")
        XCTAssertGreaterThan(catalog.stores.filter { $0.domain != nil }.count, 200)
        XCTAssertGreaterThan(catalog.stores.filter { $0.icon != nil }.count, 30)
        XCTAssertNil(Catalog.iconURL("https://altrove.example/a.png", "negozio.example"))
        XCTAssertNil(Catalog.iconURL("http://negozio.example/a.png", "negozio.example"))
        XCTAssertNotNil(Catalog.iconURL("https://www.negozio.example/a%20b.svg", "negozio.example"))
    }

    @MainActor func testSiteIconFollowsTheStore() throws {
        let folder = URL.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: folder) }
        let store = CardStore(folder: folder)
        let icon = { (color: String) throws -> StoreIcon in
            let svg = Svg.parse(Data("<svg viewBox='0 0 9 9'><rect width='9' height='9' fill='\(color)'/></svg>".utf8))
            return try XCTUnwrap(StoreIcon(Images.png(XCTUnwrap(svg?.render(side: 64)))))
        }
        let shop = Store(id: "x", name: "X", color: 0xFF112233)
        store.save(Card(id: "a", name: "X", number: "1", formatName: "ITF", color: 0xFF112233, storeId: "x"), icon: nil)
        store.replaceSiteIcon(try XCTUnwrap(store.find("a")), try icon("#ff0000"), shop)
        let first = try XCTUnwrap(store.find("a"))
        XCTAssertEqual(first.color, 0xFFFF0000)
        XCTAssertTrue(first.siteIcon)
        let edited = first.updatedAt
        store.replaceSiteIcon(first, try icon("#0000ff"), shop)
        // Una copia vecchia della tessera non sovrascrive l'immagine nuova.
        store.replaceSiteIcon(first, try icon("#00ff00"), shop)
        let second = try XCTUnwrap(store.find("a"))
        XCTAssertEqual(second.color, 0xFF0000FF)
        XCTAssertEqual(second.updatedAt, edited)
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: folder.appendingPathComponent("images").path), [second.image])
    }
}
