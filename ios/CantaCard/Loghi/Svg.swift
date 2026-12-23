import CoreGraphics
import Foundation

/// Lettore ridotto per i loghi SVG del catalogo, con le stesse regole di `Svg.kt`: forme, gruppi, colori
/// pieni e fogli di stile semplici. Testo, immagini, sfumature, maschere e filtri danno `nil`: meglio
/// nessun logo che un disegno sbagliato.
struct Svg {
    struct Shape {
        var path: CGPath
        var fill: UInt32?
        var evenOdd: Bool
        var stroke: UInt32?
        var strokeWidth: Double
    }

    static let maxBytes = 512 * 1024
    fileprivate static let maxShapes = 5_000

    var box: CGRect
    var shapes: [Shape]

    static func parse(_ data: Data) -> Svg? {
        guard data.count <= maxBytes, let root = SvgNode.parse(data), root.name == "svg" else { return nil }
        return try? SvgBuilder(root).build()
    }

    /// Disegnato con il lato lungo di `side` pixel, su fondo trasparente.
    func render(side: Int = 1024) -> CGImage? {
        let scale = Double(side) / max(box.width, box.height)
        let w = min(side, max(1, Int((box.width * scale).rounded(.up))))
        let h = min(side, max(1, Int((box.height * scale).rounded(.up))))
        guard let context = Images.context(w, h) else { return nil }
        // In un SVG l'asse verticale va verso il basso.
        context.translateBy(x: 0, y: Double(h))
        context.scaleBy(x: scale, y: -scale)
        context.translateBy(x: -box.minX, y: -box.minY)
        for shape in shapes {
            if let fill = shape.fill {
                context.addPath(shape.path)
                context.setFillColor(Self.cgColor(fill))
                context.fillPath(using: shape.evenOdd ? .evenOdd : .winding)
            }
            if let stroke = shape.stroke {
                context.addPath(shape.path)
                context.setStrokeColor(Self.cgColor(stroke))
                context.setLineWidth(shape.strokeWidth)
                context.strokePath()
            }
        }
        return context.makeImage()
    }

    private static func cgColor(_ argb: UInt32) -> CGColor {
        let part = { (shift: UInt32) -> CGFloat in CGFloat(argb >> shift & 0xFF) / 255 }
        return CGColor(srgbRed: part(16), green: part(8), blue: part(0), alpha: part(24))
    }
}

// MARK: XML

private final class SvgNode {
    let name: String
    let attrs: [String: String]
    var children: [SvgNode] = []
    var text = ""

    init(_ name: String, _ attrs: [String: String]) {
        self.name = name
        self.attrs = attrs
    }

    static func parse(_ data: Data) -> SvgNode? {
        let reader = Reader()
        let parser = XMLParser(data: data)
        parser.shouldResolveExternalEntities = false
        parser.delegate = reader
        return parser.parse() ? reader.root : nil
    }

    private final class Reader: NSObject, XMLParserDelegate {
        var root: SvgNode?
        private var stack: [SvgNode] = []
        private var count = 0

        func parser(_ parser: XMLParser, didStartElement name: String, namespaceURI: String?, qualifiedName: String?,
                    attributes: [String: String]) {
            count += 1
            if count > 10_000 || stack.count >= 48 { parser.abortParsing(); return }
            // "svg:path" → "path".
            let node = SvgNode(name.split(separator: ":").last.map(String.init) ?? name, attributes)
            if let parent = stack.last { parent.children.append(node) } else if root == nil { root = node }
            stack.append(node)
        }

        func parser(_ parser: XMLParser, didEndElement name: String, namespaceURI: String?, qualifiedName: String?) {
            _ = stack.popLast()
        }

        func parser(_ parser: XMLParser, foundCharacters string: String) { add(string) }

        func parser(_ parser: XMLParser, foundCDATA block: Data) { add(String(decoding: block, as: UTF8.self)) }

        private func add(_ string: String) {
            if let node = stack.last, node.name == "style", node.text.utf8.count < Svg.maxBytes { node.text += string }
        }
    }
}

// MARK: Forme

private struct Unsupported: Error {}

private enum SvgPaint {
    case none, current
    case color(UInt32)
}

private struct SvgStyle {
    var fill = SvgPaint.color(0xFF000000)
    var fillOpacity = 1.0
    var stroke = SvgPaint.none
    var strokeOpacity = 1.0
    var strokeWidth = 1.0
    var opacity = 1.0
    var evenOdd = false
    var color: UInt32 = 0xFF000000
    var matrix = CGAffineTransform.identity
}

private final class SvgBuilder {
    private static let properties = ["fill", "fill-opacity", "fill-rule", "stroke", "stroke-opacity", "stroke-width",
                                     "opacity", "color", "display", "visibility", "filter", "mask"]
    private static let silent: Set<String> = ["defs", "clipPath", "style", "title", "desc", "metadata", "namedview", "symbol",
                                              "linearGradient", "radialGradient", "pattern", "marker", "script"]
    private static let unsupported: Set<String> = ["text", "image", "use", "foreignObject", "svg", "switch", "mask", "filter"]

    private let root: SvgNode
    private let css: SvgCss
    private var shapes: [Svg.Shape] = []

    init(_ root: SvgNode) {
        self.root = root
        css = SvgCss(Self.styles(root))
    }

    private static func styles(_ node: SvgNode) -> String {
        (node.name == "style" ? node.text + "\n" : "") + node.children.map(styles).joined()
    }

    func build() throws -> Svg? {
        guard let box = viewBox() else { return nil }
        let style = try inherit(SvgStyle(), root, properties(root))
        for child in root.children { try walk(child, style) }
        return shapes.isEmpty ? nil : Svg(box: box, shapes: shapes)
    }

    private func viewBox() -> CGRect? {
        if let text = root.attrs["viewBox"] {
            guard let v = SvgNumbers.all(text), v.count == 4, v[2] > 0, v[3] > 0 else { return nil }
            return CGRect(x: v[0], y: v[1], width: v[2], height: v[3])
        }
        guard let w = SvgNumbers.length(root.attrs["width"]), let h = SvgNumbers.length(root.attrs["height"]), w > 0, h > 0 else { return nil }
        return CGRect(x: 0, y: 0, width: w, height: h)
    }

    private func walk(_ node: SvgNode, _ parent: SvgStyle) throws {
        if Self.silent.contains(node.name) { return }
        if Self.unsupported.contains(node.name) { throw Unsupported() }
        let props = properties(node)
        if props["display"] == "none" || props["visibility"] == "hidden" { return }
        for key in ["filter", "mask"] {
            if let value = props[key], !value.isEmpty, value != "none" { throw Unsupported() }
        }
        let style = try inherit(parent, node, props)
        let number = { (key: String) -> Double? in SvgNumbers.length(node.attrs[key]) }
        switch node.name {
        case "g", "a":
            for child in node.children { try walk(child, style) }
        case "path":
            guard let d = node.attrs["d"] else { return }
            var reader = SvgPathReader(d)
            if let path = reader.read() { try add(path, style) }
        case "rect":
            guard let w = number("width"), let h = number("height"), w > 0, h > 0 else { return }
            var rx = number("rx") ?? 0, ry = number("ry") ?? 0
            if rx <= 0 { rx = ry }
            if ry <= 0 { ry = rx }
            let rect = CGRect(x: number("x") ?? 0, y: number("y") ?? 0, width: w, height: h)
            let path = rx > 0
                ? CGPath(roundedRect: rect, cornerWidth: min(rx, w / 2), cornerHeight: min(ry, h / 2), transform: nil)
                : CGPath(rect: rect, transform: nil)
            try add(path, style)
        case "circle", "ellipse":
            guard let rx = number("rx") ?? number("r"), let ry = number("ry") ?? number("r"), rx > 0, ry > 0 else { return }
            let cx = number("cx") ?? 0, cy = number("cy") ?? 0
            try add(CGPath(ellipseIn: CGRect(x: cx - rx, y: cy - ry, width: rx * 2, height: ry * 2), transform: nil), style)
        case "polygon", "polyline":
            guard let v = node.attrs["points"].flatMap(SvgNumbers.all), v.count >= 4 else { return }
            let path = CGMutablePath()
            path.addLines(between: stride(from: 0, to: v.count - 1, by: 2).map { CGPoint(x: v[$0], y: v[$0 + 1]) })
            if node.name == "polygon" { path.closeSubpath() }
            try add(path, style)
        case "line":
            let path = CGMutablePath()
            path.move(to: CGPoint(x: number("x1") ?? 0, y: number("y1") ?? 0))
            path.addLine(to: CGPoint(x: number("x2") ?? 0, y: number("y2") ?? 0))
            // Una linea non ha area: si vede solo il contorno.
            try add(path, style, fillable: false)
        default:
            return
        }
    }

    private func add(_ path: CGPath, _ style: SvgStyle, fillable: Bool = true) throws {
        if shapes.count >= Svg.maxShapes { throw Unsupported() }
        let fill = fillable ? argb(style.fill, style, style.fillOpacity) : nil
        let m = style.matrix
        let width = style.strokeWidth * abs(m.a * m.d - m.b * m.c).squareRoot()
        let stroke = width > 0 ? argb(style.stroke, style, style.strokeOpacity) : nil
        if fill == nil && stroke == nil { return }
        var matrix = style.matrix
        guard let moved = path.copy(using: &matrix) else { return }
        shapes.append(Svg.Shape(path: moved, fill: fill, evenOdd: style.evenOdd, stroke: stroke, strokeWidth: width))
    }

    private func argb(_ paint: SvgPaint, _ style: SvgStyle, _ opacity: Double) -> UInt32? {
        let color: UInt32
        switch paint {
        case .none: return nil
        case .current: color = style.color
        case .color(let value): color = value
        }
        let alpha = UInt32(min(255, max(0, Double(color >> 24) * opacity * style.opacity)))
        return alpha == 0 ? nil : alpha << 24 | color & 0xFFFFFF
    }

    /// Attributi, poi foglio di stile, poi `style=""`.
    private func properties(_ node: SvgNode) -> [String: String] {
        var props: [String: String] = [:]
        for name in Self.properties {
            if let value = node.attrs[name] { props[name] = value.trimmingCharacters(in: .whitespacesAndNewlines) }
        }
        props.merge(css.match(node.name, node.attrs["class"], node.attrs["id"])) { $1 }
        if let inline = node.attrs["style"] { props.merge(SvgCss.declarations(inline)) { $1 } }
        return props
    }

    private func inherit(_ parent: SvgStyle, _ node: SvgNode, _ props: [String: String]) throws -> SvgStyle {
        var style = parent
        if let color = props["color"].flatMap(SvgColor.parse) { style.color = color }
        style.fill = try paint(props["fill"], parent.fill)
        style.stroke = try paint(props["stroke"], parent.stroke)
        if let v = SvgNumbers.opacity(props["fill-opacity"]) { style.fillOpacity = v }
        if let v = SvgNumbers.opacity(props["stroke-opacity"]) { style.strokeOpacity = v }
        if let v = SvgNumbers.length(props["stroke-width"]) { style.strokeWidth = v }
        if let v = SvgNumbers.opacity(props["opacity"]) { style.opacity *= v }
        if let rule = props["fill-rule"] { style.evenOdd = rule == "evenodd" }
        if let text = node.attrs["transform"] {
            guard let transform = SvgNumbers.transform(text) else { throw Unsupported() }
            style.matrix = transform.concatenating(parent.matrix)
        }
        return style
    }

    private func paint(_ value: String?, _ fallback: SvgPaint) throws -> SvgPaint {
        guard let value else { return fallback }
        switch value.lowercased() {
        case "none", "transparent": return .none
        case "currentcolor": return .current
        case "inherit": return fallback
        case let v where v.hasPrefix("url("): throw Unsupported() // sfumature e motivi
        default: return SvgColor.parse(value).map { .color($0) } ?? fallback
        }
    }
}

// MARK: Colori e stili

private enum SvgColor {
    private static let named: [String: UInt32] = [
        "black": 0xFF000000, "white": 0xFFFFFFFF, "red": 0xFFFF0000, "green": 0xFF008000, "blue": 0xFF0000FF,
        "yellow": 0xFFFFFF00, "orange": 0xFFFFA500, "gray": 0xFF808080, "grey": 0xFF808080, "silver": 0xFFC0C0C0,
        "navy": 0xFF000080, "maroon": 0xFF800000, "purple": 0xFF800080, "teal": 0xFF008080, "lime": 0xFF00FF00,
        "aqua": 0xFF00FFFF, "cyan": 0xFF00FFFF, "fuchsia": 0xFFFF00FF, "magenta": 0xFFFF00FF, "olive": 0xFF808000,
    ]

    static func parse(_ text: String) -> UInt32? {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if t.hasPrefix("#") {
            var hex = String(t.dropFirst())
            if hex.count == 3 || hex.count == 4 { hex = hex.map { "\($0)\($0)" }.joined() }
            guard hex.allSatisfy(\.isHexDigit), let value = UInt32(hex, radix: 16) else { return nil }
            if hex.count == 6 { return 0xFF000000 | value }
            return hex.count == 8 ? value << 24 | value >> 8 : nil
        }
        guard t.hasPrefix("rgb"), let open = t.firstIndex(of: "("), let close = t.firstIndex(of: ")"), open < close else { return named[t] }
        let parts = t[t.index(after: open)..<close].split { $0 == "," || $0 == " " || $0 == "/" }.map(String.init)
        guard parts.count == 3 || parts.count == 4 else { return nil }
        var argb: UInt32 = 0
        for part in parts.prefix(3) {
            let percent = part.hasSuffix("%")
            guard let v = SvgNumbers.length(percent ? String(part.dropLast()) : part) else { return nil }
            argb = argb << 8 | UInt32(min(255, max(0, percent ? v * 2.55 : v)))
        }
        guard let alpha = parts.count == 4 ? SvgNumbers.opacity(parts[3]) : 1 else { return nil }
        return UInt32(alpha * 255) << 24 | argb
    }
}

/// Solo selettori semplici (`.classe`, `#id`, `elemento`, `elemento.classe`), anche separati da virgole.
private struct SvgCss {
    private struct Rule {
        var tag: String?
        var cls: String?
        var id: String?
        var values: [String: String]
        var weight: Int { (id == nil ? 0 : 100) + (cls == nil ? 0 : 10) + (tag == nil ? 0 : 1) }
    }

    private var rules: [Rule] = []

    init(_ text: String) {
        var rest = Substring(text.replacing(#/\/\*[\s\S]*?\*\//#, with: ""))
        while rules.count < 2_000, let open = rest.firstIndex(of: "{"), let close = rest[open...].firstIndex(of: "}") {
            let selectors = rest[..<open].trimmingCharacters(in: .whitespacesAndNewlines)
            if selectors.hasPrefix("@") {
                // @media e simili: si salta il blocco intero, con le parentesi annidate.
                var depth = 0
                var end = open
                while end < rest.endIndex {
                    if rest[end] == "{" { depth += 1 }
                    if rest[end] == "}" { depth -= 1 }
                    end = rest.index(after: end)
                    if depth == 0 { break }
                }
                rest = rest[end...]
                continue
            }
            let values = Self.declarations(String(rest[rest.index(after: open)..<close]))
            for selector in selectors.split(separator: ",") {
                let s = selector.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !s.isEmpty, let m = s.wholeMatch(of: /([a-zA-Z][\w\-]*)?(?:\.([\w\-]+))?(?:#([\w\-]+))?/) else { continue }
                rules.append(Rule(tag: m.1.map(String.init), cls: m.2.map(String.init), id: m.3.map(String.init), values: values))
            }
            rest = rest[rest.index(after: close)...]
        }
    }

    /// Le regole più specifiche vincono; a pari peso l'ultima.
    func match(_ tag: String, _ classes: String?, _ id: String?) -> [String: String] {
        if rules.isEmpty { return [:] }
        let names = (classes ?? "").split(whereSeparator: \.isWhitespace).map(String.init)
        let found = rules.enumerated().filter { _, r in
            (r.tag == nil || r.tag == tag) && (r.id == nil || r.id == id) && (r.cls.map(names.contains) ?? true)
        }
        var result: [String: String] = [:]
        for (_, rule) in found.sorted(by: { ($0.element.weight, $0.offset) < ($1.element.weight, $1.offset) }) {
            result.merge(rule.values) { $1 }
        }
        return result
    }

    static func declarations(_ text: String) -> [String: String] {
        var result: [String: String] = [:]
        for part in text.split(separator: ";") {
            guard let colon = part.firstIndex(of: ":") else { continue }
            let key = part[..<colon].trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            let value = part[part.index(after: colon)...].replacingOccurrences(of: "!important", with: "")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            if !key.isEmpty && !value.isEmpty { result[key] = value }
        }
        return result
    }
}

// MARK: Numeri e tracciati

/// Numeri SVG: "1.5.5" sono due numeri, "-1-2" anche.
private struct SvgNumbers {
    let bytes: [UInt8]
    var pos = 0

    init(_ text: String) { bytes = Array(text.utf8) }

    var atEnd: Bool { pos >= bytes.count }

    private func isDigit(_ i: Int) -> Bool { i < bytes.count && bytes[i] >= 48 && bytes[i] <= 57 }

    private func isSign(_ i: Int) -> Bool { i < bytes.count && (bytes[i] == 43 || bytes[i] == 45) }

    mutating func skip() {
        while pos < bytes.count, bytes[pos] <= 32 || bytes[pos] == 44 { pos += 1 }
    }

    mutating func number() -> Double? {
        skip()
        var i = pos
        if isSign(i) { i += 1 }
        var digits = 0
        while isDigit(i) { i += 1; digits += 1 }
        if i < bytes.count, bytes[i] == 46 {
            i += 1
            while isDigit(i) { i += 1; digits += 1 }
        }
        if digits == 0 { return nil }
        if i < bytes.count, bytes[i] == 101 || bytes[i] == 69 {
            let exponent = isSign(i + 1) ? i + 2 : i + 1
            if isDigit(exponent) {
                i = exponent
                while isDigit(i) { i += 1 }
            }
        }
        guard let value = Double(String(decoding: bytes[pos..<i], as: UTF8.self)), value.isFinite else { return nil }
        pos = i
        return value
    }

    /// Un flag degli archi: una sola cifra, anche attaccata al numero dopo.
    mutating func flag() -> Bool? {
        skip()
        guard pos < bytes.count, bytes[pos] == 48 || bytes[pos] == 49 else { return nil }
        pos += 1
        return bytes[pos - 1] == 49
    }

    static func all(_ text: String) -> [Double]? {
        var reader = SvgNumbers(text)
        var values: [Double] = []
        while true {
            reader.skip()
            if reader.atEnd { return values }
            guard let value = reader.number(), values.count < 200_000 else { return nil }
            values.append(value)
        }
    }

    static func length(_ text: String?) -> Double? {
        guard var t = text?.trimmingCharacters(in: .whitespacesAndNewlines) else { return nil }
        if t.hasSuffix("px") { t.removeLast(2) }
        guard let values = all(t), values.count == 1 else { return nil }
        return values[0]
    }

    static func opacity(_ text: String?) -> Double? {
        guard let t = text?.trimmingCharacters(in: .whitespacesAndNewlines) else { return nil }
        let value = t.hasSuffix("%") ? length(String(t.dropLast())).map { $0 / 100 } : length(t)
        return value.map { min(1, max(0, $0)) }
    }

    static func transform(_ text: String) -> CGAffineTransform? {
        var result = CGAffineTransform.identity
        var rest = Substring(text)
        while true {
            rest = rest.drop { $0.isWhitespace || $0 == "," }
            if rest.isEmpty { return result }
            guard let open = rest.firstIndex(of: "("), let close = rest.firstIndex(of: ")"), open < close,
                  let v = all(String(rest[rest.index(after: open)..<close])) else { return nil }
            let name = rest[..<open].trimmingCharacters(in: .whitespacesAndNewlines)
            guard let step = one(name, v) else { return nil }
            result = step.concatenating(result)
            rest = rest[rest.index(after: close)...]
        }
    }

    private static func one(_ name: String, _ v: [Double]) -> CGAffineTransform? {
        let radians = (v.first ?? 0) * .pi / 180
        switch (name, v.count) {
        case ("matrix", 6): return CGAffineTransform(a: v[0], b: v[1], c: v[2], d: v[3], tx: v[4], ty: v[5])
        case ("translate", 1): return CGAffineTransform(translationX: v[0], y: 0)
        case ("translate", 2): return CGAffineTransform(translationX: v[0], y: v[1])
        case ("scale", 1): return CGAffineTransform(scaleX: v[0], y: v[0])
        case ("scale", 2): return CGAffineTransform(scaleX: v[0], y: v[1])
        case ("rotate", 1): return CGAffineTransform(rotationAngle: radians)
        case ("rotate", 3):
            return CGAffineTransform(translationX: v[1], y: v[2]).rotated(by: radians).translatedBy(x: -v[1], y: -v[2])
        case ("skewX", 1): return CGAffineTransform(a: 1, b: 0, c: tan(radians), d: 1, tx: 0, ty: 0)
        case ("skewY", 1): return CGAffineTransform(a: 1, b: tan(radians), c: 0, d: 1, tx: 0, ty: 0)
        default: return nil
        }
    }
}

/// L'attributo `d`. Si ferma al primo errore e tiene quello già letto, come vuole la regola SVG.
private struct SvgPathReader {
    private var numbers: SvgNumbers
    private let path = CGMutablePath()
    private var at = CGPoint.zero
    private var start = CGPoint.zero
    private var control = CGPoint.zero
    private var last: Character = " "
    private var moved = false

    init(_ data: String) { numbers = SvgNumbers(data) }

    mutating func read() -> CGPath? {
        var command: Character = " "
        while true {
            numbers.skip()
            if numbers.atEnd { break }
            let c = Character(UnicodeScalar(numbers.bytes[numbers.pos]))
            if c.isLetter {
                command = c
                numbers.pos += 1
                if c == "Z" || c == "z" {
                    if moved { path.closeSubpath() }
                    at = start
                    last = "Z"
                    continue
                }
            } else if command == " " || command == "Z" || command == "z" {
                break
            }
            if !run(command) { break }
            // Dopo uno "sposta", le coppie seguenti sono linee.
            if command == "M" { command = "L" } else if command == "m" { command = "l" }
        }
        return moved ? path : nil
    }

    private mutating func point(_ relative: Bool) -> CGPoint? {
        guard let x = numbers.number(), let y = numbers.number() else { return nil }
        return relative ? CGPoint(x: at.x + x, y: at.y + y) : CGPoint(x: x, y: y)
    }

    private func reflected(_ commands: String) -> CGPoint {
        commands.contains(last) ? CGPoint(x: 2 * at.x - control.x, y: 2 * at.y - control.y) : at
    }

    private mutating func run(_ command: Character) -> Bool {
        let relative = command.isLowercase
        let name = Character(command.uppercased())
        if !moved && name != "M" { return false }
        switch name {
        case "M":
            guard let p = point(relative) else { return false }
            path.move(to: p)
            moved = true
            at = p
            start = p
        case "L":
            guard let p = point(relative) else { return false }
            line(p)
        case "H":
            guard let x = numbers.number() else { return false }
            line(CGPoint(x: relative ? at.x + x : x, y: at.y))
        case "V":
            guard let y = numbers.number() else { return false }
            line(CGPoint(x: at.x, y: relative ? at.y + y : y))
        case "C":
            guard let a = point(relative), let b = point(relative), let p = point(relative) else { return false }
            cubic(a, b, p)
        case "S":
            let a = reflected("CS")
            guard let b = point(relative), let p = point(relative) else { return false }
            cubic(a, b, p)
        case "Q":
            guard let c = point(relative), let p = point(relative) else { return false }
            quad(c, p)
        case "T":
            let c = reflected("QT")
            guard let p = point(relative) else { return false }
            quad(c, p)
        case "A":
            guard let rx = numbers.number(), let ry = numbers.number(), let angle = numbers.number(),
                  let large = numbers.flag(), let sweep = numbers.flag(), let p = point(relative) else { return false }
            arc(abs(rx), abs(ry), angle * .pi / 180, large, sweep, p)
        default:
            return false
        }
        last = name
        return true
    }

    private mutating func line(_ p: CGPoint) {
        path.addLine(to: p)
        at = p
    }

    private mutating func cubic(_ a: CGPoint, _ b: CGPoint, _ p: CGPoint) {
        path.addCurve(to: p, control1: a, control2: b)
        control = b
        at = p
    }

    private mutating func quad(_ c: CGPoint, _ p: CGPoint) {
        path.addQuadCurve(to: p, control: c)
        control = c
        at = p
    }

    /// Arco ellittico (SVG 1.1, appendice F.6): un arco di cerchio unitario, poi allargato e ruotato.
    private mutating func arc(_ rx0: Double, _ ry0: Double, _ phi: Double, _ large: Bool, _ sweep: Bool, _ end: CGPoint) {
        if at == end { return }
        if rx0 == 0 || ry0 == 0 { line(end); return }
        let dx = (at.x - end.x) / 2, dy = (at.y - end.y) / 2
        let x = cos(phi) * dx + sin(phi) * dy
        let y = cos(phi) * dy - sin(phi) * dx
        let lambda = (x * x) / (rx0 * rx0) + (y * y) / (ry0 * ry0)
        let grow = lambda > 1 ? lambda.squareRoot() : 1
        let rx = rx0 * grow, ry = ry0 * grow
        let den = rx * rx * y * y + ry * ry * x * x
        let num = max(0, rx * rx * ry * ry - den)
        var factor = den == 0 ? 0 : (num / den).squareRoot()
        if large == sweep { factor = -factor }
        let cx = factor * rx * y / ry, cy = -factor * ry * x / rx
        let from = atan2((y - cy) / ry, (x - cx) / rx)
        let to = atan2((-y - cy) / ry, (-x - cx) / rx)
        let centerX = cos(phi) * cx - sin(phi) * cy + (at.x + end.x) / 2
        let centerY = sin(phi) * cx + cos(phi) * cy + (at.y + end.y) / 2
        let matrix = CGAffineTransform(translationX: centerX, y: centerY).rotated(by: phi).scaledBy(x: rx, y: ry)
        var delta = to - from
        if sweep && delta < 0 { delta += 2 * .pi }
        if !sweep && delta > 0 { delta -= 2 * .pi }
        path.addRelativeArc(center: .zero, radius: 1, startAngle: from, delta: delta, transform: matrix)
        at = end
    }
}
