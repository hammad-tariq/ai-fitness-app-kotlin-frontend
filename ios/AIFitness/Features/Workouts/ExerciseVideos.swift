import Foundation
import CryptoKit

/// A demo video uploaded for an exercise in the admin panel (any focus category).
struct ExerciseVideo: Equatable {
    let name: String
    let focus: String
    let videoURL: URL
    let thumbnailURL: URL?
}

/// Exercise demo videos from `/api/exercises`. The list is fetched once per app run and
/// matched to the app's built-in exercises by name, so "Push ups" on the server plays for
/// the app's "Push-ups" and "Plank" for "Planks", whatever category it was uploaded under.
actor ExerciseVideoRepository {
    static let shared = ExerciseVideoRepository()

    private var byName: [String: ExerciseVideo]?
    private var loading: Task<[String: ExerciseVideo], Never>?

    /// The video for an exercise called `exerciseName`, or nil when none was uploaded.
    func video(for exerciseName: String) async -> ExerciseVideo? {
        await load()[Self.normalize(exerciseName)]
    }

    /// Videos for `exerciseNames`, in order, skipping exercises without one.
    func videos(for exerciseNames: [String]) async -> [ExerciseVideo] {
        let all = await load()
        var seen = Set<URL>()
        return exerciseNames.compactMap { all[Self.normalize($0)] }.filter { seen.insert($0.videoURL).inserted }
    }

    private func load() async -> [String: ExerciseVideo] {
        if let byName { return byName }
        if let loading { return await loading.value }
        let task = Task<[String: ExerciseVideo], Never> {
            guard let items = try? await Self.fetchAll() else { return [:] }
            // Several entries can share a name: only entries with a video are kept, the first one wins.
            var map: [String: ExerciseVideo] = [:]
            for item in items where map[Self.normalize(item.name)] == nil {
                map[Self.normalize(item.name)] = item
            }
            return map
        }
        loading = task
        let map = await task.value
        loading = nil
        // A failed fetch is retried next time instead of being remembered as "no videos".
        if !map.isEmpty { byName = map }
        return map
    }

    private static func fetchAll() async throws -> [ExerciseVideo] {
        let request = try ApiClient.shared.request("/api/exercises?limit=500")
        let json = try await ApiClient.shared.sendJSON(request)
        return json.array("items").compactMap { item in
            guard let video = item.string("video_url"), let url = URL(string: video) else { return nil }
            return ExerciseVideo(
                name: item.string("name") ?? "",
                focus: item.string("focus") ?? "",
                videoURL: url,
                thumbnailURL: item.string("thumbnail_url").flatMap(URL.init(string:))
            )
        }
    }

    /// "Push-ups", "Push ups" and "push up" all become "pushup".
    static func normalize(_ name: String) -> String {
        var key = String(name.lowercased().filter { $0.isLetter || $0.isNumber })
        if key.hasSuffix("s") { key.removeLast() }
        return key
    }
}

/// Exercise videos are kept on disk once downloaded, so loops, later sets and later
/// workouts play from the phone instead of streaming the clip again.
actor ExerciseVideoCache {
    static let shared = ExerciseVideoCache()

    private let folder: URL
    private var queue: [URL] = []
    private var worker: Task<Void, Never>?

    private init() {
        let caches = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
        folder = caches.appendingPathComponent("exercise_videos", isDirectory: true)
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    /// Where a downloaded copy of `remote` lives (it may not exist yet).
    nonisolated func localFile(for remote: URL) -> URL {
        let digest = SHA256.hash(data: Data(remote.absoluteString.utf8))
        let name = digest.map { String(format: "%02x", $0) }.joined()
        let ext = remote.pathExtension.isEmpty ? "mp4" : remote.pathExtension
        let caches = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
        return caches.appendingPathComponent("exercise_videos/\(name).\(ext)")
    }

    /// The cached file when the whole clip is on the phone, else the remote URL to stream.
    nonisolated func playableURL(for remote: URL) -> URL {
        let local = localFile(for: remote)
        return FileManager.default.fileExists(atPath: local.path) ? local : remote
    }

    /// Downloads `urls` in this order, replacing whatever was queued before.
    func prefetch(_ urls: [URL]) {
        var seen = Set<URL>()
        queue = urls.filter { seen.insert($0).inserted }
        if worker == nil {
            worker = Task { await self.drain() }
        }
    }

    private func drain() async {
        while !queue.isEmpty {
            let url = queue.removeFirst()
            let target = localFile(for: url)
            if FileManager.default.fileExists(atPath: target.path) { continue }
            // Failures (e.g. offline) just move on; the player streams the clip if needed.
            if let result = try? await URLSession.shared.download(from: url),
               let http = result.1 as? HTTPURLResponse, (200...299).contains(http.statusCode) {
                try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
                try? FileManager.default.removeItem(at: target)
                try? FileManager.default.moveItem(at: result.0, to: target)
            }
        }
        worker = nil
    }
}
