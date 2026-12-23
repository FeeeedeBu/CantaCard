import Foundation

/// Trova le icone dichiarate da un sito, con lo stesso ordine di `SiteIconParser.kt`:
/// manifest PWA → apple-touch-icon → `link rel="icon"` → `/favicon.ico`. Solo HTTPS, niente SVG.
enum SiteIconParser {
    struct Candidate: Equatable {
        var url: URL
        var size: Int
    }

    struct Page {
        var manifest: URL?
        var appleTouch: [Candidate] = []
        var icons: [Candidate] = []
    }

    static func parsePage(_ html: String, base: URL) -> Page {
        var page = Page()
        for tag in html.matches(of: /(?i)<link\b[^>]*>/) {
            let attrs = attributes(String(tag.output))
            guard let rel = attrs["rel"]?.lowercased().split(whereSeparator: \.isWhitespace), let href = attrs["href"] else { continue }
            if rel.contains("manifest") {
                if page.manifest == nil { page.manifest = resolve(href, base) }
                continue
            }
            if isSvg(href, attrs["type"]) { continue }
            guard let url = resolve(href, base) else { continue }
            let size = largestSize(attrs["sizes"])
            if rel.contains("apple-touch-icon") || rel.contains("apple-touch-icon-precomposed") {
                page.appleTouch.append(Candidate(url: url, size: size > 0 ? size : 180))
            } else if rel.contains("icon") {
                page.icons.append(Candidate(url: url, size: size))
            }
        }
        page.appleTouch = sortBySize(page.appleTouch)
        page.icons = sortBySize(page.icons)
        return page
    }

    static func parseManifest(_ data: Data, base: URL) -> [Candidate] {
        guard let root = try? CardJson.object(data) else { return [] }
        let found = root.objects("icons").compactMap { item -> Candidate? in
            guard let icon = item, let src = icon.text("src"), !isSvg(src, icon.text("type")) else { return nil }
            let purposes = (icon.text("purpose") ?? "").lowercased().split(whereSeparator: \.isWhitespace)
            if !purposes.isEmpty && purposes.allSatisfy({ $0 == "monochrome" }) { return nil }
            return resolve(src, base).map { Candidate(url: $0, size: largestSize(icon.text("sizes"))) }
        }
        return sortBySize(found)
    }

    static func ordered(_ page: Page, manifest: [Candidate], base: URL) -> [URL] {
        var seen = Set<URL>()
        let all = (manifest + page.appleTouch + page.icons).map(\.url) + [resolve("/favicon.ico", base)].compactMap { $0 }
        return all.filter { seen.insert($0).inserted }
    }

    static func resolve(_ href: String, _ base: URL) -> URL? {
        let text = href.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let url = URL(string: text, relativeTo: base)?.absoluteURL,
              url.scheme?.lowercased() == "https", url.host()?.isEmpty == false else { return nil }
        return url
    }

    static func largestSize(_ sizes: String?) -> Int {
        (sizes ?? "").matches(of: /(\d{1,5})\s*[xX]\s*(\d{1,5})/).map { max(Int($0.1) ?? 0, Int($0.2) ?? 0) }.max() ?? 0
    }

    /// Prima tra 96 e 512 px (le più grandi), poi le enormi, poi quelle senza misura, infine le piccole.
    static func sortBySize(_ list: [Candidate]) -> [Candidate] {
        func rank(_ size: Int) -> (Int, Int) {
            switch size {
            case 96...512: (0, -size)
            case 513...: (1, size)
            case 0: (2, 0)
            default: (3, -size)
            }
        }
        return list.enumerated().sorted { a, b in
            let x = rank(a.element.size), y = rank(b.element.size)
            return x == y ? a.offset < b.offset : x < y
        }.map(\.element)
    }

    private static func isSvg(_ href: String, _ type: String?) -> Bool {
        let path = href.prefix { $0 != "?" && $0 != "#" }
        return type?.lowercased().contains("svg") == true || path.lowercased().hasSuffix(".svg")
    }

    private static func attributes(_ tag: String) -> [String: String] {
        var result: [String: String] = [:]
        for m in tag.matches(of: /([a-zA-Z:\-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))/) {
            let value = String(m.2 ?? m.3 ?? m.4 ?? "")
            result[m.1.lowercased()] = value.replacingOccurrences(of: "&quot;", with: "\"")
                .replacingOccurrences(of: "&#39;", with: "'").replacingOccurrences(of: "&#x2F;", with: "/")
                .replacingOccurrences(of: "&amp;", with: "&")
        }
        return result
    }
}
