import SwiftUI

extension Color {
    static let coral = Color(argb: 0xFFFF7A59)
    static let sun = Color(argb: 0xFFFFC857)

    /// Colore scelto dall'utente, sempre opaco.
    var argb: UInt32 {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0
        UIColor(self).getRed(&r, green: &g, blue: &b, alpha: nil)
        let byte = { (v: CGFloat) in UInt32((min(1, max(0, v)) * 255).rounded()) }
        return 0xFF000000 | byte(r) << 16 | byte(g) << 8 | byte(b)
    }
}

extension Card {
    var onColor: Color { .on(color) }
    var usesDarkText: Bool { Color.needsDarkText(color) }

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

/// Logo o foto della tessera, o iniziale su un cerchio.
struct CardIcon: View {
    @Environment(CardStore.self) private var store
    let card: Card
    let size: CGFloat

    var body: some View {
        CardMark(name: card.name, color: card.color, image: Images.load(store.imageURL(card.image)), size: size)
    }
}
