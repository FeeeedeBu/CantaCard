import SwiftUI

/// Il logo del negozio su un tondo bianco, o l'iniziale. Si scarica solo se la riga resta sullo schermo.
struct StoreLogo: View {
    let store: Store
    var size: CGFloat = 36
    @State private var icon: StoreIcon?

    var body: some View {
        Group {
            if let icon {
                Image(uiImage: icon.image).resizable().scaledToFit().padding(size * 0.14)
                    .frame(width: size, height: size)
                    .background(.white, in: Circle())
                    .overlay { Circle().strokeBorder(.black.opacity(0.1)) }
            } else {
                Text(Card.initial(of: store.name)).font(.headline).foregroundStyle(.white)
                    .frame(width: size, height: size)
                    .background(Color(argb: store.color ?? CardColors.forName(store.name)), in: Circle())
            }
        }
        .accessibilityHidden(true)
        .task(id: store.id) {
            icon = await SiteIcons.shared.cached(store)
            try? await Task.sleep(for: .milliseconds(400))
            if Task.isCancelled { return }
            if let fresh = await SiteIcons.shared.icon(for: store) { icon = fresh }
        }
    }
}
