import Foundation

/// Colori automatici delle tessere, uguali a quelli dell'app Android.
enum CardColors {
    static let palette: [UInt32] = [
        0xFFC62828, 0xFFAD1457, 0xFF6A1B9A, 0xFF4527A0,
        0xFF283593, 0xFF1565C0, 0xFF00838F, 0xFF00695C,
        0xFF2E7D32, 0xFF9E9D24, 0xFFEF6C00, 0xFF4E342E,
    ]

    static func forName(_ name: String) -> UInt32 {
        let key = name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        // Lo stesso `hashCode` delle stringhe di Java, così il colore coincide tra i telefoni.
        let hash = key.utf16.reduce(Int32(0)) { $0 &* 31 &+ Int32($1) }
        let count = Int(palette.count)
        return palette[((Int(hash) % count) + count) % count]
    }

    static func automatic(name: String, store: Store?) -> UInt32 { store?.color ?? forName(name) }

    /// `true` se il colore non è stato scelto a mano.
    static func isAutomatic(_ color: UInt32, name: String, store: Store?) -> Bool {
        color == forName(name) || color == store?.color || store?.formerColors.contains(color) == true
    }

    static func toHex(_ color: UInt32) -> String {
        color >> 24 == 0xFF ? String(format: "#%06X", color & 0xFFFFFF) : String(format: "#%08X", color)
    }

    static func parse(_ text: String?) -> UInt32? {
        guard var hex = text?.trimmingCharacters(in: .whitespaces) else { return nil }
        if hex.hasPrefix("#") { hex.removeFirst() }
        guard hex.allSatisfy(\.isHexDigit), let value = UInt32(hex, radix: 16) else { return nil }
        switch hex.count {
        case 6: return 0xFF000000 | value
        case 8: return value
        default: return nil
        }
    }
}
