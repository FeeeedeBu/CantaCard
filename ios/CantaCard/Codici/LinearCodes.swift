import Foundation

/// Codici a barre lineari: un `Bool` per modulo, `true` = barra.
enum LinearCodes {
    // MARK: EAN e UPC

    private static let left = ["0001101", "0011001", "0010011", "0111101", "0100011",
                               "0110001", "0101111", "0111011", "0110111", "0001011"].map(bits)
    private static let right = left.map { $0.map { !$0 } }
    private static let mirrored = right.map { Array($0.reversed()) }
    /// Quali cifre di sinistra usano l'alfabeto speculare, secondo la prima cifra dell'EAN-13.
    private static let ean13Parity = [0x00, 0x0B, 0x0D, 0x0E, 0x13, 0x19, 0x1C, 0x15, 0x16, 0x1A]
    private static let upcEParity = [0x38, 0x34, 0x32, 0x31, 0x2C, 0x26, 0x23, 0x2A, 0x29, 0x25]

    static func ean13(_ text: String) -> [Bool]? {
        guard let d = checked(text, 13) else { return nil }
        let half = (1...6).flatMap { i in (ean13Parity[d[0]] >> (6 - i)) & 1 == 1 ? mirrored[d[i]] : left[d[i]] }
        let end: [Bool] = d[7...12].flatMap { right[$0] }
        return [bits("101"), half, bits("01010"), end, bits("101")].flatMap { $0 }
    }

    static func ean8(_ text: String) -> [Bool]? {
        guard let d = checked(text, 8) else { return nil }
        let start: [Bool] = d[0...3].flatMap { left[$0] }
        let end: [Bool] = d[4...7].flatMap { right[$0] }
        return [bits("101"), start, bits("01010"), end, bits("101")].flatMap { $0 }
    }

    static func upcE(_ text: String) -> [Bool]? {
        guard var d = digits(text), d.count == 7 || d.count == 8, d[0] <= 1 else { return nil }
        let check = checkDigit(expandUpcE(d))
        if d.count == 7 { d.append(check) } else if d[7] != check { return nil }
        let parity = d[0] == 0 ? upcEParity[check] : upcEParity[check] ^ 0x3F
        let code = (1...6).flatMap { i in (parity >> (6 - i)) & 1 == 1 ? mirrored[d[i]] : left[d[i]] }
        return bits("101") + code + bits("010101")
    }

    /// Le 11 cifre della UPC-A corrispondente, senza controllo.
    static func expandUpcE(_ d: [Int]) -> [Int] {
        let c = Array(d[1...6])
        switch c[5] {
        case 0, 1, 2: return [d[0], c[0], c[1], c[5], 0, 0, 0, 0, c[2], c[3], c[4]]
        case 3: return [d[0], c[0], c[1], c[2], 0, 0, 0, 0, 0, c[3], c[4]]
        case 4: return [d[0], c[0], c[1], c[2], c[3], 0, 0, 0, 0, 0, c[4]]
        default: return [d[0], c[0], c[1], c[2], c[3], c[4], 0, 0, 0, 0, c[5]]
        }
    }

    static func checkDigit(_ digits: [Int]) -> Int {
        let sum = digits.reversed().enumerated().reduce(0) { $0 + $1.element * ($1.offset % 2 == 0 ? 3 : 1) }
        return (10 - sum % 10) % 10
    }

    /// Cifre con il controllo: aggiunto se manca, `nil` se sbagliato.
    private static func checked(_ text: String, _ length: Int) -> [Int]? {
        guard let d = digits(text) else { return nil }
        if d.count == length - 1 { return d + [checkDigit(d)] }
        return d.count == length && checkDigit(Array(d.dropLast())) == d[length - 1] ? d : nil
    }

    // MARK: Code 128

    /// Larghezze di barre e spazi per ogni valore; 103-105 sono gli inizi A, B e C, 106 la fine.
    static let code128Widths = """
    212222 222122 222221 121223 121322 131222 122213 122312 132212 221213 221312 231212 112232 122132 122231 113222 \
    123122 123221 223211 221132 221231 213212 223112 312131 311222 321122 321221 312212 322112 322211 212123 212321 \
    232121 111323 131123 131321 112313 132113 132311 211313 231113 231311 112133 112331 132131 113123 113321 133121 \
    313121 211331 231131 213113 213311 213131 311123 311321 331121 312113 312311 332111 314111 221411 431111 111224 \
    111422 121124 121421 141122 141221 112214 112412 122114 122411 142112 142211 241211 221114 413111 241112 134111 \
    111242 121142 121241 114212 124112 124211 411212 421112 421211 212141 214121 412121 111143 111341 131141 114113 \
    114311 411113 411311 113141 114131 311141 411131 211412 211214 211232 2331112
    """.split(separator: " ").map(String.init)

    /// Alfabeti B e C (coppie di cifre). I caratteri di controllo non sono ammessi.
    static func code128(_ text: String) -> [Bool]? {
        let chars = Array(text.utf8)
        guard chars.count <= 80, chars.allSatisfy({ (32...126).contains($0) }) else { return nil }
        var values: [Int] = []
        var inC = false
        var i = 0
        while i < chars.count {
            let run = chars[i...].prefix { (48...57).contains($0) }.count
            if inC {
                if run >= 2 {
                    values.append(Int(chars[i] - 48) * 10 + Int(chars[i + 1] - 48))
                    i += 2
                    continue
                }
                values.append(100)
                inC = false
            } else {
                // Conviene passare alle coppie con 4 cifre all'inizio o alla fine, 6 in mezzo.
                let edge = i == 0 || i + run == chars.count
                if run % 2 == 0 && (run >= (edge ? 4 : 6) || (run == 2 && chars.count == 2)) {
                    values.append(i == 0 ? 105 : 99)
                    inC = true
                    continue
                }
                if i == 0 { values.append(104) }
            }
            values.append(Int(chars[i]) - 32)
            i += 1
        }
        let sum = values.enumerated().reduce(0) { $0 + $1.element * max(1, $1.offset) }
        return (values + [sum % 103, 106]).flatMap { widths(code128Widths[$0]) }
    }

    // MARK: Code 39 e Code 93

    private static let alphabet39 = Array("0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. $/+%")
    private static let patterns39 = [
        0x034, 0x121, 0x061, 0x160, 0x031, 0x130, 0x070, 0x025, 0x124, 0x064,
        0x109, 0x049, 0x148, 0x019, 0x118, 0x058, 0x00D, 0x10C, 0x04C, 0x01C,
        0x103, 0x043, 0x142, 0x013, 0x112, 0x052, 0x007, 0x106, 0x046, 0x016,
        0x181, 0x0C1, 0x1C0, 0x091, 0x190, 0x0D0, 0x085, 0x184, 0x0C4, 0x0A8,
        0x0A2, 0x08A, 0x02A,
    ]
    private static let star39 = 0x094

    static func code39(_ text: String) -> [Bool]? {
        var chars = Array(text)
        if !chars.allSatisfy(alphabet39.contains) {
            // Minuscole e simboli: coppie dell'alfabeto esteso, come fa ZXing.
            guard let pairs = extended(text, native: Set("0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. ")) else { return nil }
            chars = pairs.flatMap { [$0.shift, $0.char].compactMap { $0 } }
        }
        guard chars.count <= 80 else { return nil }
        let codes = [star39] + chars.map { patterns39[alphabet39.firstIndex(of: $0)!] } + [star39]
        return Array(codes.map { wideNarrow($0, 9) }.joined(separator: [false]))
    }

    private static let patterns93 = [
        0x114, 0x148, 0x144, 0x142, 0x128, 0x124, 0x122, 0x150, 0x112, 0x10A,
        0x1A8, 0x1A4, 0x1A2, 0x194, 0x192, 0x18A, 0x168, 0x164, 0x162, 0x134,
        0x11A, 0x158, 0x14C, 0x146, 0x12C, 0x116, 0x1B4, 0x1B2, 0x1AC, 0x1A6,
        0x196, 0x19A, 0x16C, 0x166, 0x136, 0x13A, 0x12E, 0x1D4, 0x1D2, 0x1CA,
        0x16E, 0x176, 0x1AE, 0x126, 0x1DA, 0x1D6, 0x132, 0x15E,
    ]

    static func code93(_ text: String) -> [Bool]? {
        guard let pairs = extended(text, native: Set(alphabet39)) else { return nil }
        let shifts: [Character: Int] = ["$": 43, "%": 44, "/": 45, "+": 46]
        var values = pairs.flatMap { pair -> [Int] in
            [pair.shift.map { shifts[$0]! }, alphabet39.firstIndex(of: pair.char)!].compactMap { $0 }
        }
        guard values.count <= 80 else { return nil }
        for limit in [20, 15] {
            var sum = 0
            for (offset, value) in values.reversed().enumerated() { sum += value * (offset % limit + 1) }
            values.append(sum % 47)
        }
        var modules: [Bool] = []
        for value in [47] + values + [47] {
            let pattern: Int = patterns93[value]
            for bit in 0..<9 { modules.append((pattern >> (8 - bit)) & 1 == 1) }
        }
        modules.append(true)
        return modules
    }

    /// Ogni carattere ASCII come carattere semplice o coppia "spostamento + lettera".
    private static func extended(_ text: String, native: Set<Character>) -> [(shift: Character?, char: Character)]? {
        func letter(_ n: Int) -> Character { Character(UnicodeScalar(UInt8(65 + n))) }
        var result: [(shift: Character?, char: Character)] = []
        for c in text {
            guard let ascii = c.asciiValue, c != "\r\n" else { return nil }
            let a = Int(ascii)
            if native.contains(c) { result.append((nil, c)); continue }
            switch a {
            case 0: result.append(("%", "U"))
            case 1...26: result.append(("$", letter(a - 1)))
            case 27...31: result.append(("%", letter(a - 27)))
            case 33...47, 58: result.append(("/", letter(a - 33)))
            case 59...63: result.append(("%", letter(a - 59 + 5)))
            case 64: result.append(("%", "V"))
            case 91...95: result.append(("%", letter(a - 91 + 10)))
            case 96: result.append(("%", "W"))
            case 97...122: result.append(("+", letter(a - 97)))
            case 123...127: result.append(("%", letter(a - 123 + 15)))
            default: return nil
            }
        }
        return result
    }

    // MARK: Codabar e ITF

    private static let alphabetCodabar = Array("0123456789-$:/.+ABCD")
    private static let patternsCodabar = [
        0x003, 0x006, 0x009, 0x060, 0x012, 0x042, 0x021, 0x024, 0x030, 0x048,
        0x00C, 0x018, 0x045, 0x051, 0x054, 0x015, 0x01A, 0x029, 0x00B, 0x00E,
    ]

    /// Senza lettere di inizio e fine si usa A, come ZXing.
    static func codabar(_ text: String) -> [Bool]? {
        let guardTwins: [Character: Character] = ["T": "A", "N": "B", "*": "C", "E": "D"]
        let isGuard = { (c: Character) in "ABCD".contains(c) || guardTwins[c] != nil }
        var chars = Array(text.uppercased())
        if chars.count >= 2, isGuard(chars[0]), isGuard(chars[chars.count - 1]) {
            chars[0] = guardTwins[chars[0]] ?? chars[0]
            chars[chars.count - 1] = guardTwins[chars[chars.count - 1]] ?? chars[chars.count - 1]
        } else {
            chars = ["A"] + chars + ["A"]
        }
        guard chars.dropFirst().dropLast().allSatisfy({ alphabetCodabar.prefix(16).contains($0) }) else { return nil }
        return Array(chars.map { wideNarrow(patternsCodabar[alphabetCodabar.firstIndex(of: $0)!], 7) }.joined(separator: [false]))
    }

    private static let patternsItf = ["11331", "31113", "13113", "33111", "11313",
                                      "31311", "13311", "11133", "31131", "13131"].map { $0.map { $0.wholeNumberValue! } }

    static func itf(_ text: String) -> [Bool]? {
        guard let d = digits(text), d.count % 2 == 0, d.count <= 80 else { return nil }
        let pairs = stride(from: 0, to: d.count, by: 2).map { i in
            zip(patternsItf[d[i]], patternsItf[d[i + 1]]).map { "\($0)\($1)" }.joined()
        }
        return widths("1111" + pairs.joined()) + widths("311")
    }

    // MARK: Comuni

    private static func digits(_ text: String) -> [Int]? {
        let d = text.compactMap { $0.isASCII ? $0.wholeNumberValue : nil }
        return d.count == text.count && !d.isEmpty ? d : nil
    }

    private static func bits(_ text: String) -> [Bool] { text.map { $0 == "1" } }

    /// "212" → due moduli di barra, uno di spazio, due di barra.
    private static func widths(_ text: String) -> [Bool] {
        var modules: [Bool] = []
        var bar = true
        for width in text.compactMap(\.wholeNumberValue) {
            modules += [Bool](repeating: bar, count: width)
            bar.toggle()
        }
        return modules
    }

    /// Bit a 1 = elemento largo (due moduli).
    private static func wideNarrow(_ pattern: Int, _ count: Int) -> [Bool] {
        var modules: [Bool] = []
        for i in 0..<count {
            let wide = (pattern >> (count - 1 - i)) & 1 == 1
            modules += [Bool](repeating: i % 2 == 0, count: wide ? 2 : 1)
        }
        return modules
    }
}
