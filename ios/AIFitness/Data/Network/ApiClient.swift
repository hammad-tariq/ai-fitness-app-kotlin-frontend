import Foundation

/// Base URL and API key, read from `Secrets.plist` (git-ignored; copy
/// `Config/Secrets.example.plist`). They match FITNESS_API_BASE_URL and FITNESS_API_KEY in
/// the Android app's local.properties.
enum ApiConfig {
    private static let values: [String: Any] = {
        guard
            let url = Bundle.main.url(forResource: "Secrets", withExtension: "plist"),
            let data = try? Data(contentsOf: url),
            let plist = try? PropertyListSerialization.propertyList(from: data, format: nil),
            let dict = plist as? [String: Any]
        else { return [:] }
        return dict
    }()

    static var apiKey: String {
        ((values["FITNESS_API_KEY"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static var baseURL: String {
        var url = ((values["FITNESS_API_BASE_URL"] as? String) ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        if url.isEmpty { url = "https://fitness.aimtech.tech" }
        while url.hasSuffix("/") { url.removeLast() }
        return url
    }
}

/// A failed request, with the server's own message when it sent one.
struct ApiError: LocalizedError {
    let message: String
    var status: Int? = nil

    var errorDescription: String? { message }

    /// Message to show for any error from a request.
    static func message(for error: Error) -> String {
        if let api = error as? ApiError { return api.message }
        if let url = error as? URLError {
            switch url.code {
            case .notConnectedToInternet, .networkConnectionLost, .dataNotAllowed:
                return "No internet connection. Check your connection and try again."
            case .timedOut:
                return "The server took too long to answer. Please try again."
            default:
                return "Couldn't reach the server. Please try again."
            }
        }
        return error.localizedDescription
    }
}

extension Error {
    /// True when the task was cancelled (the user left the screen); not something to show.
    var isCancellation: Bool {
        if self is CancellationError { return true }
        if let url = self as? URLError, url.code == .cancelled { return true }
        return false
    }
}

/// One URLSession for the whole app, like the Android `Http` object.
final class ApiClient {
    static let shared = ApiClient()

    private let session: URLSession
    /// AI replies can take a while.
    private let slowSession: URLSession

    private init() {
        let normal = URLSessionConfiguration.default
        normal.timeoutIntervalForRequest = 60
        normal.timeoutIntervalForResource = 90
        session = URLSession(configuration: normal)

        let slow = URLSessionConfiguration.default
        slow.timeoutIntervalForRequest = 90
        slow.timeoutIntervalForResource = 120
        slowSession = URLSession(configuration: slow)
    }

    /// Request to the fitness API with the API key and, when given, the client id.
    func request(
        _ pathAndQuery: String,
        method: String = "GET",
        clientId: String? = nil,
        json: [String: Any]? = nil
    ) throws -> URLRequest {
        guard let url = URL(string: ApiConfig.baseURL + pathAndQuery) else {
            throw ApiError(message: "Invalid address: \(pathAndQuery)")
        }
        var request = URLRequest(url: url)
        request.httpMethod = method
        request.setValue(ApiConfig.apiKey, forHTTPHeaderField: "X-API-Key")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if let clientId {
            request.setValue(clientId, forHTTPHeaderField: "X-Client-Id")
        }
        if let json {
            request.httpBody = try JSONSerialization.data(withJSONObject: json)
            request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        }
        return request
    }

    /// Sends the request and returns the body. Throws an [ApiError] with the server's
    /// message (`detail` or `message`) for any status outside 200-299.
    func send(_ request: URLRequest, slow: Bool = false) async throws -> Data {
        let (data, response) = try await (slow ? slowSession : session).data(for: request)
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200...299).contains(status) else {
            throw ApiError(message: Self.errorMessage(data, status: status), status: status)
        }
        return data
    }

    /// Sends the request and parses the body as a JSON object.
    func sendJSON(_ request: URLRequest, slow: Bool = false) async throws -> JSONObject {
        let data = try await send(request, slow: slow)
        return try JSONObject.parse(data)
    }

    /// The API's error text (`detail` or `message`), or a generic message.
    static func errorMessage(_ data: Data, status: Int) -> String {
        let raw = String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if raw.isEmpty { return "Request failed (\(status))" }
        guard
            let any = try? JSONSerialization.jsonObject(with: data),
            let dict = any as? [String: Any]
        else { return raw }
        if let detail = dict["detail"] {
            if let list = detail as? [[String: Any]], let msg = list.first?["msg"] as? String {
                return msg
            }
            if let text = detail as? String { return text }
            return "\(detail)"
        }
        if let message = dict["message"] as? String { return message }
        return raw
    }
}

/// Percent-encodes a value for a query string.
func encodeQuery(_ value: String) -> String {
    var allowed = CharacterSet.urlQueryAllowed
    allowed.remove(charactersIn: "&=+?#/")
    return value.addingPercentEncoding(withAllowedCharacters: allowed) ?? value
}
