import Foundation

/// Day arithmetic shared with the Android app: days are counted from 1970-01-01 in the
/// phone's time zone, and weeks start on Monday.
enum DayMath {
    /// Today as days since 1970-01-01 in the phone's time zone.
    static func todayEpochDay(_ date: Date = Date()) -> Int {
        let offset = TimeInterval(TimeZone.current.secondsFromGMT(for: date))
        return Int(floor((date.timeIntervalSince1970 + offset) / 86_400))
    }

    /// Monday on or before `epochDay` (1970-01-01 was a Thursday).
    static func monday(of epochDay: Int) -> Int {
        epochDay - floorMod(epochDay + 3, 7)
    }

    static func floorMod(_ a: Int, _ b: Int) -> Int {
        let r = a % b
        return r < 0 ? r + b : r
    }

    /// The phone's own calendar date as yyyy-MM-dd.
    static func localDateString(_ date: Date = Date()) -> String {
        dayFormatter.string(from: date)
    }

    private static let dayFormatter: DateFormatter = {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = .current
        f.dateFormat = "yyyy-MM-dd"
        return f
    }()
}

/// Times as the server sends them, e.g. 2026-11-30T13:43:10.176690Z (microseconds, UTC).
enum ServerTime {
    /// The time, or nil when `raw` is blank or not a time. A time without a zone is read as UTC.
    static func parse(_ raw: String?) -> Date? {
        guard let raw = raw?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty else {
            return nil
        }
        // Drop fractional seconds, then try with and without a zone.
        let trimmed = raw.replacingOccurrences(of: #"\.\d+"#, with: "", options: .regularExpression)
        for formatter in formatters {
            if let date = formatter.date(from: trimmed) { return date }
        }
        return nil
    }

    private static let formatters: [DateFormatter] = {
        ["yyyy-MM-dd'T'HH:mm:ssXXXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss"].map { pattern in
            let f = DateFormatter()
            f.calendar = Calendar(identifier: .gregorian)
            f.locale = Locale(identifier: "en_US_POSIX")
            f.timeZone = TimeZone(identifier: "UTC")
            f.dateFormat = pattern
            return f
        }
    }()
}
