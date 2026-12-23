import SwiftUI

/// Tessere preferite, poi le più usate: quante ne stanno.
struct FavoritesWidgetView: View {
    /// `nil` = l'app non ha ancora scritto niente, o manca la cartella in comune.
    let cards: [WidgetCard]?
    let rows: Int
    let image: (WidgetCard) -> UIImage?

    var body: some View {
        if let cards, !cards.isEmpty {
            // Con poche tessere una riga vuota in meno, ma mai tessere altissime.
            let rows = min(self.rows, max(2, (cards.count + 3) / 4))
            Grid(horizontalSpacing: 10, verticalSpacing: 10) {
                ForEach(0..<rows, id: \.self) { row in
                    GridRow {
                        ForEach(0..<4, id: \.self) { column in
                            let index = row * 4 + column
                            if index < cards.count { tile(cards[index]) } else { Color.clear }
                        }
                    }
                }
            }
        } else {
            WidgetMessage(text: cards == nil ? "Apri CantaCard per vedere qui le tessere" : "Nessuna tessera")
        }
    }

    private func tile(_ card: WidgetCard) -> some View {
        Link(destination: card.url) {
            VStack(spacing: 6) {
                CardMark(name: card.name, color: card.color, image: image(card), size: 40)
                Text(card.name).font(.caption2.weight(.semibold)).lineLimit(2).multilineTextAlignment(.center)
                    .minimumScaleFactor(0.8)
            }
            .foregroundStyle(Color.on(card.color))
            .padding(5)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(Color(argb: card.color), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        }
    }
}

/// Una tessera sola: lo sfondo è tutto del suo colore.
struct CardWidgetView: View {
    let card: WidgetCard?
    let missing: String
    let image: (WidgetCard) -> UIImage?

    var body: some View {
        if let card {
            VStack(spacing: 10) {
                CardMark(name: card.name, color: card.color, image: image(card), size: 64)
                Text(card.name).font(.headline).lineLimit(2).multilineTextAlignment(.center).minimumScaleFactor(0.8)
            }
            .foregroundStyle(Color.on(card.color))
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            WidgetMessage(text: missing)
        }
    }
}

private struct WidgetMessage: View {
    let text: String

    var body: some View {
        VStack(spacing: 8) {
            Image(systemName: "creditcard").font(.title2).foregroundStyle(Color.brand)
            Text(text).font(.footnote).foregroundStyle(.secondary).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}
