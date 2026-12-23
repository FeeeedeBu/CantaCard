import Compression
import Foundation

/// Lo zip dei backup, senza librerie. In scrittura le voci non sono compresse (le immagini lo sono già).
enum BackupZip {
    struct Contents {
        var json: Data
        var images: [String: Data]
    }

    private static let maxEntries = 5_000
    private static let maxJson = 10 * 1024 * 1024
    private static let maxImage = 2 * 1024 * 1024
    private static let maxTotal = 200 * 1024 * 1024

    /// `nil` se non è uno zip valido o non contiene `cantacard.json`.
    static func read(_ data: Data) -> Contents? {
        let bytes = [UInt8](data)
        // Le dimensioni si leggono dall'indice in fondo: Android le scrive solo lì, non prima di ogni voce.
        guard let end = endRecord(bytes) else { return nil }
        let count = int16(bytes, end + 10)
        var at = int32(bytes, end + 16)
        guard count <= maxEntries else { return nil }

        var json: Data?
        var images: [String: Data] = [:]
        var total = 0
        for _ in 0..<count {
            guard at + 46 <= bytes.count, int32(bytes, at) == 0x02014B50 else { return nil }
            let nameLength = int16(bytes, at + 28)
            guard at + 46 + nameLength <= bytes.count else { return nil }
            let name = String(decoding: bytes[(at + 46)..<(at + 46 + nameLength)], as: UTF8.self)
            if name == BackupFormat.jsonEntry {
                guard let content = entry(bytes, at, limit: maxJson) else { return nil }
                json = content
            } else if BackupFormat.isImageEntry(name), images[name] == nil,
                      // Immagine troppo grande o rovinata: la tessera resta senza.
                      let content = entry(bytes, at, limit: maxImage) {
                total += content.count
                guard total <= maxTotal else { return nil }
                images[name] = content
            }
            at += 46 + nameLength + int16(bytes, at + 30) + int16(bytes, at + 32)
        }
        return json.map { Contents(json: $0, images: images) }
    }

    static func write(json: Data, images: [String: Data]) -> Data {
        var out = Data(), index = Data()
        let entries = [(BackupFormat.jsonEntry, json)] + images.sorted { $0.key < $1.key }.map { ($0.key, $0.value) }
        for (name, content) in entries {
            let nameBytes = Data(name.utf8)
            let offset = out.count
            // Versione, nomi in UTF-8, nessuna compressione, data fissa (1/1/1980), CRC, dimensioni.
            var common = Data()
            common.put16(20); common.put16(0x0800); common.put16(0); common.put16(0); common.put16(0x21)
            common.put32(crc32(content)); common.put32(UInt32(content.count)); common.put32(UInt32(content.count))
            common.put16(UInt16(nameBytes.count)); common.put16(0)
            out.put32(0x04034B50); out.append(common); out.append(nameBytes); out.append(content)
            index.put32(0x02014B50); index.put16(20); index.append(common)
            index.put16(0); index.put16(0); index.put16(0); index.put32(0); index.put32(UInt32(offset))
            index.append(nameBytes)
        }
        let start = out.count
        out.append(index)
        out.put32(0x06054B50); out.put16(0); out.put16(0)
        out.put16(UInt16(entries.count)); out.put16(UInt16(entries.count))
        out.put32(UInt32(index.count)); out.put32(UInt32(start)); out.put16(0)
        return out
    }

    private static func endRecord(_ b: [UInt8]) -> Int? {
        guard b.count >= 22 else { return nil }
        return stride(from: b.count - 22, through: max(0, b.count - 22 - 65_535), by: -1).first { int32(b, $0) == 0x06054B50 }
    }

    /// Contenuto della voce descritta nell'indice alla posizione `at`, controllato con il CRC.
    private static func entry(_ b: [UInt8], _ at: Int, limit: Int) -> Data? {
        let method = int16(b, at + 10), crc = int32(b, at + 16)
        let packed = int32(b, at + 20), size = int32(b, at + 24), local = int32(b, at + 42)
        guard size <= limit, local + 30 <= b.count, int32(b, local) == 0x04034B50 else { return nil }
        let start = local + 30 + int16(b, local + 26) + int16(b, local + 28)
        guard start + packed <= b.count else { return nil }
        let content: Data
        switch method {
        case 0:
            guard packed == size else { return nil }
            content = Data(b[start..<(start + packed)])
        case 8:
            if size == 0 { return Data() }
            var output = [UInt8](repeating: 0, count: size)
            let written = b.withUnsafeBufferPointer { source in
                // COMPRESSION_ZLIB è il "deflate" puro degli zip.
                compression_decode_buffer(&output, size, source.baseAddress! + start, packed, nil, COMPRESSION_ZLIB)
            }
            guard written == size else { return nil }
            content = Data(output)
        default:
            return nil
        }
        return Int(crc32(content)) == crc ? content : nil
    }

    private static func int16(_ b: [UInt8], _ i: Int) -> Int { Int(b[i]) | Int(b[i + 1]) << 8 }
    private static func int32(_ b: [UInt8], _ i: Int) -> Int { int16(b, i) | int16(b, i + 2) << 16 }

    private static let crcTable: [UInt32] = (0..<256).map { n in
        (0..<8).reduce(UInt32(n)) { c, _ in c & 1 == 1 ? 0xEDB88320 ^ (c >> 1) : c >> 1 }
    }

    static func crc32(_ data: Data) -> UInt32 {
        ~data.reduce(~UInt32(0)) { crcTable[Int(($0 ^ UInt32($1)) & 0xFF)] ^ ($0 >> 8) }
    }
}

private extension Data {
    mutating func put16(_ v: UInt16) { append(UInt8(v & 0xFF)); append(UInt8(v >> 8)) }
    mutating func put32(_ v: UInt32) { put16(UInt16(v & 0xFFFF)); put16(UInt16(v >> 16)) }
}
