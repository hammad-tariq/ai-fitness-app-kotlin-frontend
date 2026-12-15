import Foundation

/// Lenient reader over a JSON object, like org.json's `optString` / `optInt` on Android:
/// missing keys, nulls and wrong types give nil instead of failing the whole response.
struct JSONObject {
    let raw: [String: Any]

    init(_ raw: [String: Any]) {
        self.raw = raw
    }

    init?(any: Any?) {
        guard let dict = any as? [String: Any] else { return nil }
        raw = dict
    }

    static func parse(_ data: Data) throws -> JSONObject {
        let any = try JSONSerialization.jsonObject(with: data)
        guard let dict = any as? [String: Any] else {
            throw ApiError(message: "Unexpected response from the server.")
        }
        return JSONObject(dict)
    }

    /// Parses a top-level JSON array of objects.
    static func parseArray(_ data: Data) throws -> [JSONObject] {
        let any = try JSONSerialization.jsonObject(with: data)
        guard let list = any as? [Any] else {
            throw ApiError(message: "Unexpected response from the server.")
        }
        return list.compactMap { JSONObject(any: $0) }
    }

    func has(_ key: String) -> Bool {
        guard let value = raw[key] else { return false }
        return !(value is NSNull)
    }

    /// Trimmed, non-blank string; numbers are turned into text.
    func string(_ key: String) -> String? {
        guard let value = raw[key], !(value is NSNull) else { return nil }
        let text: String
        if let s = value as? String {
            text = s
        } else if let n = value as? NSNumber {
            text = n.stringValue
        } else {
            return nil
        }
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }

    func int(_ key: String) -> Int? {
        guard let value = raw[key], !(value is NSNull) else { return nil }
        if let n = value as? NSNumber { return n.intValue }
        if let s = value as? String { return Int(s) ?? Double(s).map { Int($0) } }
        return nil
    }

    func double(_ key: String) -> Double? {
        guard let value = raw[key], !(value is NSNull) else { return nil }
        if let n = value as? NSNumber {
            let d = n.doubleValue
            return d.isNaN ? nil : d
        }
        if let s = value as? String { return Double(s) }
        return nil
    }

    func bool(_ key: String) -> Bool? {
        guard let value = raw[key], !(value is NSNull) else { return nil }
        if let b = value as? Bool { return b }
        if let n = value as? NSNumber { return n.boolValue }
        if let s = value as? String { return ["true", "1", "yes"].contains(s.lowercased()) }
        return nil
    }

    func object(_ key: String) -> JSONObject? {
        JSONObject(any: raw[key])
    }

    func array(_ key: String) -> [JSONObject] {
        guard let list = raw[key] as? [Any] else { return [] }
        return list.compactMap { JSONObject(any: $0) }
    }

    func strings(_ key: String) -> [String] {
        guard let list = raw[key] as? [Any] else { return [] }
        return list.compactMap { item in
            if let s = item as? String {
                let t = s.trimmingCharacters(in: .whitespacesAndNewlines)
                return t.isEmpty ? nil : t
            }
            if let n = item as? NSNumber { return n.stringValue }
            return nil
        }
    }
}
