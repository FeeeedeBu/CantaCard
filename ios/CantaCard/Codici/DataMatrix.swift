import Foundation

/// Data Matrix ECC 200 quadrati fino a 48 moduli (174 byte): Core Image non li sa generare.
enum DataMatrix {
    /// Lato, byte di dati, byte di correzione, lato delle regioni.
    private static let sizes = [
        (10, 3, 5, 8), (12, 5, 7, 10), (14, 8, 10, 12), (16, 12, 12, 14), (18, 18, 14, 16), (20, 22, 18, 18),
        (22, 30, 20, 20), (24, 36, 24, 22), (26, 44, 28, 24), (32, 62, 36, 14), (36, 86, 42, 16),
        (40, 114, 48, 18), (44, 144, 56, 20), (48, 174, 68, 22),
    ]

    static func encode(_ text: String) -> [[Bool]]? {
        guard let latin = text.data(using: .isoLatin1), var data = codewords([UInt8](latin)),
              let (side, capacity, correction, region) = sizes.first(where: { $0.1 >= data.count }) else { return nil }
        // Riempimento: 129, poi valori "mescolati" secondo la posizione.
        if data.count < capacity { data.append(129) }
        while data.count < capacity {
            let value = 129 + (149 * (data.count + 1)) % 253 + 1
            data.append(value <= 254 ? value : value - 254)
        }
        let regions = side / (region + 2)
        let inner = regions * region
        let placed = placement(data + errorCorrection(data, correction), inner)

        var rows = [[Bool]](repeating: [Bool](repeating: false, count: side), count: side)
        for y in 0..<side {
            for x in 0..<side {
                let rx = x % (region + 2), ry = y % (region + 2)
                if rx == 0 || ry == region + 1 {
                    rows[y][x] = true
                } else if ry == 0 {
                    rows[y][x] = rx % 2 == 0
                } else if rx == region + 1 {
                    rows[y][x] = ry % 2 == 1
                } else {
                    let cx = x / (region + 2) * region + rx - 1
                    let cy = y / (region + 2) * region + ry - 1
                    rows[y][x] = placed[cy * inner + cx]
                }
            }
        }
        return rows
    }

    /// Codifica ASCII: coppie di cifre in un byte, caratteri oltre il 127 con il prefisso 235.
    private static func codewords(_ bytes: [UInt8]) -> [Int]? {
        var result: [Int] = []
        var i = 0
        let digit = { (b: UInt8) in (48...57).contains(b) }
        while i < bytes.count {
            if i + 1 < bytes.count, digit(bytes[i]), digit(bytes[i + 1]) {
                result.append(Int(bytes[i] - 48) * 10 + Int(bytes[i + 1] - 48) + 130)
                i += 2
            } else {
                if bytes[i] > 127 { result.append(235) }
                result.append(Int(bytes[i] & 127) + 1)
                i += 1
            }
        }
        return result.isEmpty ? nil : result
    }

    /// Reed-Solomon sul campo a 256 elementi con polinomio 0x12D.
    private static func errorCorrection(_ data: [Int], _ count: Int) -> [Int] {
        func multiply(_ a: Int, _ b: Int) -> Int {
            var a = a, b = b, product = 0
            while b > 0 {
                if b & 1 == 1 { product ^= a }
                a <<= 1
                if a & 0x100 != 0 { a ^= 0x12D }
                b >>= 1
            }
            return product
        }
        // Generatore (x - 2)(x - 2²)…, coefficienti dal grado più alto, senza il primo (1).
        var generator = [1]
        var root = 1
        for _ in 0..<count {
            root = multiply(root, 2)
            var next = generator + [0]
            for (i, value) in generator.enumerated() { next[i + 1] ^= multiply(value, root) }
            generator = next
        }
        var rest = [Int](repeating: 0, count: count)
        for value in data {
            let factor = value ^ rest[0]
            rest = Array(rest.dropFirst()) + [0]
            for i in 0..<count { rest[i] ^= multiply(generator[i + 1], factor) }
        }
        return rest
    }

    /// Disposizione dei bit secondo l'allegato F della norma.
    private static func placement(_ codewords: [Int], _ n: Int) -> [Bool] {
        var cells = [Bool?](repeating: nil, count: n * n)
        var index = 0

        func module(_ row: Int, _ col: Int, _ bit: Int) {
            var row = row, col = col
            if row < 0 { row += n; col += 4 - (n + 4) % 8 }
            if col < 0 { col += n; row += 4 - (n + 4) % 8 }
            cells[row * n + col] = codewords[index] >> (8 - bit) & 1 == 1
        }
        func place(_ positions: [(Int, Int)]) {
            guard index < codewords.count else { return }
            for (i, p) in positions.enumerated() { module(p.0, p.1, i + 1) }
            index += 1
        }
        func utah(_ r: Int, _ c: Int) {
            place([(r - 2, c - 2), (r - 2, c - 1), (r - 1, c - 2), (r - 1, c - 1),
                   (r - 1, c), (r, c - 2), (r, c - 1), (r, c)])
        }

        var row = 4, col = 0
        repeat {
            if row == n && col == 0 {
                place([(n - 1, 0), (n - 1, 1), (n - 1, 2), (0, n - 2), (0, n - 1), (1, n - 1), (2, n - 1), (3, n - 1)])
            }
            if row == n - 2 && col == 0 && n % 4 != 0 {
                place([(n - 3, 0), (n - 2, 0), (n - 1, 0), (0, n - 4), (0, n - 3), (0, n - 2), (0, n - 1), (1, n - 1)])
            }
            if row == n - 2 && col == 0 && n % 8 == 4 {
                place([(n - 3, 0), (n - 2, 0), (n - 1, 0), (0, n - 2), (0, n - 1), (1, n - 1), (2, n - 1), (3, n - 1)])
            }
            if row == n + 4 && col == 2 && n % 8 == 0 {
                place([(n - 1, 0), (n - 1, n - 1), (0, n - 3), (0, n - 2), (0, n - 1), (1, n - 3), (1, n - 2), (1, n - 1)])
            }
            repeat {
                if row < n && col >= 0 && cells[row * n + col] == nil { utah(row, col) }
                row -= 2; col += 2
            } while row >= 0 && col < n
            row += 1; col += 3
            repeat {
                if row >= 0 && col < n && cells[row * n + col] == nil { utah(row, col) }
                row += 2; col -= 2
            } while row < n && col >= 0
            row += 3; col += 1
        } while row < n || col < n
        if cells[n * n - 1] == nil {
            cells[n * n - 1] = true
            cells[(n - 2) * n + n - 2] = true
        }
        return cells.map { $0 ?? false }
    }
}
