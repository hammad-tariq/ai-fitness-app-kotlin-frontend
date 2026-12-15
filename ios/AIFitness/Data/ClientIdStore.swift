import Foundation

/// The random id this phone uses with the API (`X-Client-Id`). There are no accounts: the
/// server keeps each phone's coach chats, scans and other data under this id.
enum ClientIdStore {
    private static let key = "client_id"

    static func getOrCreate() -> String {
        let defaults = UserDefaults.standard
        if let existing = defaults.string(forKey: key), !existing.isEmpty {
            return existing
        }
        let created = UUID().uuidString.lowercased()
        defaults.set(created, forKey: key)
        return created
    }
}
