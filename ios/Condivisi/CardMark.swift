import SwiftUI

extension Color {
    static let brand = Color(uiColor: UIColor { $0.userInterfaceStyle == .dark ? UIColor(argb: 0xFF5EEAD4) : UIColor(argb: 0xFF0F766E) })

    init(argb: UInt32) { self.init(uiColor: UIColor(argb: argb)) }

    /// Bianco o quasi nero, secondo quanto è chiaro il colore sotto.
    static func on(_ color: UInt32) -> Color { needsDarkText(color) ? Color(argb: 0xFF111111) : .white }

    static func needsDarkText(_ color: UInt32) -> Bool {
        let channel = { (shift: UInt32) -> Double in
            let v = Double(color >> shift & 0xFF) / 255
            return v <= 0.04045 ? v / 12.92 : pow((v + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0) > 0.55
    }
}

extension UIColor {
    convenience init(argb: UInt32) {
        let part = { (shift: UInt32) in CGFloat(argb >> shift & 0xFF) / 255 }
        self.init(red: part(16), green: part(8), blue: part(0), alpha: part(24))
    }
}

/// Il logo su un tondo bianco, la foto che riempie il tondo, o l'iniziale.
struct CardMark: View {
    let name: String
    let color: UInt32
    let image: UIImage?
    let size: CGFloat

    var body: some View {
        Group {
            if let image {
                // Più larga che alta: è la foto della tessera, non un logo.
                if image.size.width > image.size.height * 1.3 {
                    Image(uiImage: image).resizable().scaledToFill()
                } else {
                    Image(uiImage: image).resizable().scaledToFit().padding(size * 0.14)
                        .frame(width: size, height: size).background(.white)
                }
            } else {
                Text(name.first { $0.isLetter || $0.isNumber }.map { String($0).uppercased() } ?? "?")
                    .font(.system(size: size * 0.46, weight: .bold))
                    .foregroundStyle(Color.on(color))
                    .frame(width: size, height: size)
                    .background(Color.on(color).opacity(0.2))
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .accessibilityHidden(true)
    }
}
