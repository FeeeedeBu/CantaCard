import SwiftUI

extension Color {
    static let brand = Color(uiColor: UIColor { $0.userInterfaceStyle == .dark ? UIColor(argb: 0xFF5EEAD4) : UIColor(argb: 0xFF0F766E) })
    static let coral = Color(argb: 0xFFFF7A59)
    static let sun = Color(argb: 0xFFFFC857)

    init(argb: UInt32) { self.init(uiColor: UIColor(argb: argb)) }

    /// Colore scelto dall'utente, sempre opaco.
    var argb: UInt32 {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0
        UIColor(self).getRed(&r, green: &g, blue: &b, alpha: nil)
        let byte = { (v: CGFloat) in UInt32((min(1, max(0, v)) * 255).rounded()) }
        return 0xFF000000 | byte(r) << 16 | byte(g) << 8 | byte(b)
    }
}

extension UIColor {
    convenience init(argb: UInt32) {
        let part = { (shift: UInt32) in CGFloat(argb >> shift & 0xFF) / 255 }
        self.init(red: part(16), green: part(8), blue: part(0), alpha: part(24))
    }
}

extension Card {
    /// Bianco o quasi nero, secondo quanto è chiaro il colore della tessera.
    var onColor: Color { usesDarkText ? Color(argb: 0xFF14201E) : .white }

    var usesDarkText: Bool {
        let channel = { (shift: UInt32) -> Double in
            let v = Double(color >> shift & 0xFF) / 255
            return v <= 0.04045 ? v / 12.92 : pow((v + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0) > 0.45
    }

    var expiryText: String? {
        guard let days = daysToExpiry(), days <= 30 else { return nil }
        switch days {
        case ..<0: return "Scaduta"
        case 0: return "Scade oggi"
        case 1: return "Scade domani"
        default: return "Scade tra \(days) giorni"
        }
    }
}

// MARK: Liquid Glass (iOS 26), con un ripiego per le versioni precedenti

extension View {
    @ViewBuilder func glassButton() -> some View {
        if #available(iOS 26.0, *) { buttonStyle(.glass) } else { buttonStyle(.bordered) }
    }

    @ViewBuilder func glassProminentButton() -> some View {
        if #available(iOS 26.0, *) { buttonStyle(.glassProminent) } else { buttonStyle(.borderedProminent) }
    }

    @ViewBuilder func glassPanel(cornerRadius: CGFloat) -> some View {
        let shape = RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
        if #available(iOS 26.0, *) { glassEffect(.regular, in: shape) } else { background(.regularMaterial, in: shape) }
    }
}

/// Immagine della tessera, o iniziale su un cerchio.
struct CardIcon: View {
    @Environment(CardStore.self) private var store
    let card: Card
    let size: CGFloat

    var body: some View {
        Group {
            if let url = store.imageURL(card.image), let image = UIImage(contentsOfFile: url.path) {
                Image(uiImage: image).resizable().scaledToFill().background(.white)
            } else {
                Text(card.initial)
                    .font(.system(size: size * 0.46, weight: .bold))
                    .foregroundStyle(card.onColor)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(card.onColor.opacity(0.2))
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .accessibilityHidden(true)
    }
}
