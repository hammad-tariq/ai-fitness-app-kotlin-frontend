import Foundation

/// Food scanning and the scan log (`/api/food-scans/...`), plus the food database lookup
/// that fills in calories when the analyzer found none.
struct FoodScanApi {
    private let client = ApiClient.shared

    /// Longest the food-database lookup may add to a scan (each search can take ~6 s).
    private static let enrichTimeout: Duration = .seconds(20)
    /// Newest scans checked for one day's totals; far more than anyone logs in a day.
    private static let dayTotalsPageSize = 50

    func analyze(jpeg: Data, clientId: String) async throws -> FoodScanAnalyzeResult {
        let boundary = "Boundary-\(UUID().uuidString)"
        var body = Data()
        body.append("--\(boundary)\r\n".data(using: .utf8)!)
        body.append("Content-Disposition: form-data; name=\"file\"; filename=\"food.jpg\"\r\n".data(using: .utf8)!)
        body.append("Content-Type: image/jpeg\r\n\r\n".data(using: .utf8)!)
        body.append(jpeg)
        body.append("\r\n--\(boundary)--\r\n".data(using: .utf8)!)

        var request = try client.request("/api/food-scans/analyze", method: "POST", clientId: clientId)
        request.setValue("multipart/form-data; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
        request.httpBody = body
        let draft = FoodScanAnalyzeResult(json: try await client.sendJSON(request, slow: true))
        return await completeNutrition(draft)
    }

    /// Looks up calories and macros when the analysis came back without them. Best effort:
    /// after `enrichTimeout` the result is returned as it is, and the page offers to try again.
    func completeNutrition(_ result: FoodScanAnalyzeResult) async -> FoodScanAnalyzeResult {
        await withTaskGroup(of: FoodScanAnalyzeResult?.self) { group in
            group.addTask { await enrichNutritionIfMissing(result) }
            group.addTask {
                try? await Task.sleep(for: Self.enrichTimeout)
                return nil
            }
            let first = await group.next() ?? nil
            group.cancelAll()
            return first ?? result
        }
    }

    func listLogs(clientId: String, limit: Int? = nil, offset: Int = 0) async throws -> [FoodScanLogSummary] {
        var query = "client_id=\(encodeQuery(clientId))&offset=\(offset)"
        if let limit { query += "&limit=\(limit)" }
        let request = try client.request("/api/food-scans/logs?\(query)", clientId: clientId)
        return try await client.sendJSON(request).array("items").map(FoodScanLogSummary.init(json:))
    }

    /// Calories and macros of the scans logged today (on the phone's calendar). The list only
    /// has calories, so that day's scans are fetched for their macros.
    func todayTotals(clientId: String) async throws -> ScanDayTotals {
        let today = DayMath.localDateString()
        let logs = try await listLogs(clientId: clientId, limit: Self.dayTotalsPageSize).filter { log in
            ServerTime.parse(log.loggedAt).map { DayMath.localDateString($0) } == today
        }
        let macros = await withTaskGroup(of: FoodScanMacros?.self) { group in
            for log in logs {
                group.addTask { try? await getLog(clientId: clientId, logId: log.id).macros }
            }
            var all: [FoodScanMacros?] = []
            for await m in group { all.append(m) }
            return all
        }
        return ScanDayTotals(
            count: logs.count,
            kcal: logs.reduce(0) { $0 + $1.totalKcal },
            proteinG: macros.reduce(0) { $0 + ($1?.proteinG ?? 0) },
            carbsG: macros.reduce(0) { $0 + ($1?.carbsG ?? 0) },
            fatG: macros.reduce(0) { $0 + ($1?.fatG ?? 0) }
        )
    }

    /// One logged scan with its macros and foods.
    func getLog(clientId: String, logId: Int) async throws -> FoodScanLogDetail {
        let request = try client.request("/api/food-scans/logs/\(logId)?client_id=\(encodeQuery(clientId))", clientId: clientId)
        let json = try await client.sendJSON(request)
        return FoodScanLogDetail(
            id: json.int("id") ?? logId,
            macros: FoodScanMacros(json: json.object("macros")),
            items: json.array("items").map(FoodScanItem.init(json:))
        )
    }

    func deleteLogs(clientId: String, ids: [Int]) async throws {
        let request = try client.request(
            "/api/food-scans/logs",
            method: "DELETE",
            clientId: clientId,
            json: ["client_id": clientId, "ids": ids]
        )
        _ = try await client.send(request)
    }

    func addToLog(_ result: FoodScanAnalyzeResult, clientId: String) async throws {
        var macros: [String: Any] = [:]
        if let v = result.macros.proteinG { macros["protein_g"] = v }
        if let v = result.macros.carbsG { macros["carbs_g"] = v }
        if let v = result.macros.fatG { macros["fat_g"] = v }
        if let v = result.macros.fiberG { macros["fiber_g"] = v }
        if let v = result.macros.sugarG { macros["sugar_g"] = v }

        let items: [[String: Any]] = result.items.map { item in
            var json: [String: Any] = ["name": item.name, "grams": item.grams, "kcal": item.kcal]
            if let v = item.foodId { json["food_id"] = v }
            if let v = item.label { json["label"] = v }
            if let v = item.confidence { json["confidence"] = v }
            if let v = item.proteinG { json["protein_g"] = v }
            if let v = item.carbsG { json["carbs_g"] = v }
            if let v = item.fatG { json["fat_g"] = v }
            if let v = item.fiberG { json["fiber_g"] = v }
            return json
        }

        var payload: [String: Any] = [
            "client_id": clientId,
            "title": result.title,
            // From the phone's clock: the server's suggestion is based on UTC.
            "meal_type": MealType.at().rawValue,
            "servings": result.servings,
            "total_grams": result.totalGrams,
            "total_kcal": result.totalKcal,
            "macros": macros,
            "items": items,
        ]
        if let tag = result.tag, !tag.isEmpty { payload["tag"] = tag }
        if let v = result.predictedLabel { payload["predicted_label"] = v }
        if let v = result.confidence { payload["confidence"] = v }

        let request = try client.request("/api/food-scans/logs", method: "POST", clientId: clientId, json: payload)
        _ = try await client.send(request)
    }

    // MARK: - Food database lookup

    private struct FoodSearchHit {
        let id: Int
        let name: String
        let caloriesPer100g: Double?
    }

    private struct NutritionCalcHit {
        let foodId: Int
        let foodName: String
        let isApproximate: Bool
        let caloriesKcal: Double?
        let proteinG: Double?
        let carbsG: Double?
        let fatG: Double?
        let fiberG: Double?
        let sugarG: Double?
    }

    /// The analyzer often returns a title and label with food_id null and no calories when its
    /// label isn't mapped in the database. Fill them in via foods/search + nutrition/calculate.
    private func enrichNutritionIfMissing(_ draft: FoodScanAnalyzeResult) async -> FoodScanAnalyzeResult {
        guard draft.macros.isEmpty || draft.totalKcal <= 0 else { return draft }

        var seeds: [String] = []
        func addSeed(_ raw: String?, isLabel: Bool) {
            var text = raw ?? ""
            if isLabel { text = text.replacingOccurrences(of: "_", with: " ") }
            text = text.trimmingCharacters(in: .whitespaces)
            guard !text.isEmpty, !seeds.contains(where: { $0.lowercased() == text.lowercased() }) else { return }
            seeds.append(text)
        }
        addSeed(draft.predictedLabel, isLabel: true)
        addSeed(draft.title, isLabel: false)
        addSeed(draft.items.first?.label, isLabel: true)
        addSeed(draft.items.first?.name, isLabel: false)
        guard !seeds.isEmpty else { return draft }

        let grams = draft.totalGrams > 0 ? draft.totalGrams : 300
        var bestMatch: FoodSearchHit?
        var bestScore = 0
        for seed in seeds {
            if Task.isCancelled { return draft }
            let matcher = SeedMatcher(seed)
            let hits = await withTaskGroup(of: [FoodSearchHit].self) { group in
                for variant in Self.queryVariants(seed) {
                    group.addTask { await searchFoods(variant) }
                }
                var all: [FoodSearchHit] = []
                for await list in group { all.append(contentsOf: list) }
                return all
            }
            let top = hits
                .filter { ($0.caloriesPer100g ?? 0) > 0 }
                .map { ($0, matcher.score($0.name)) }
                .filter { $0.1 > 0 }
                .sorted { a, b in a.1 != b.1 ? a.1 > b.1 : a.0.name.count < b.0.name.count }
                .first
            if let top, top.1 > bestScore {
                bestScore = top.1
                bestMatch = top.0
            }
            if bestScore >= 300 { break }
        }

        guard let match = bestMatch,
              let nutrition = await calculateNutrition(foodId: match.id, servingGrams: grams,
                                                       predictedLabel: draft.predictedLabel, confidence: draft.confidence)
        else { return draft }

        var item = draft.items.first ?? FoodScanItem(
            name: nutrition.foodName,
            foodId: nutrition.foodId,
            label: draft.predictedLabel,
            confidence: draft.confidence,
            grams: grams,
            kcal: 0
        )
        item.name = nutrition.foodName.isEmpty ? draft.title : nutrition.foodName
        item.foodId = nutrition.foodId
        item.grams = grams
        item.kcal = nutrition.caloriesKcal ?? 0
        item.proteinG = nutrition.proteinG
        item.carbsG = nutrition.carbsG
        item.fatG = nutrition.fatG
        item.fiberG = nutrition.fiberG

        var result = draft
        if result.title.isEmpty { result.title = nutrition.foodName }
        if (result.tag ?? "").isEmpty {
            result.tag = nutrition.isApproximate ? "Approximate; estimated from food database" : "Estimated from food database"
        }
        result.totalGrams = grams
        result.totalKcal = nutrition.caloriesKcal ?? 0
        result.macros = FoodScanMacros(
            proteinG: nutrition.proteinG,
            carbsG: nutrition.carbsG,
            fatG: nutrition.fatG,
            fiberG: nutrition.fiberG,
            sugarG: nutrition.sugarG
        )
        result.items = [item]
        return result
    }

    /// Search hits for `query`; empty on any failure (this lookup is optional).
    private func searchFoods(_ query: String) async -> [FoodSearchHit] {
        guard let request = try? client.request("/api/foods/search?q=\(encodeQuery(query))&limit=20"),
              let data = try? await client.send(request),
              let list = try? JSONObject.parseArray(data) else { return [] }
        return list.compactMap { obj in
            guard let id = obj.int("id"), let name = obj.string("name") else { return nil }
            return FoodSearchHit(id: id, name: name, caloriesPer100g: obj.double("calories_per_100g"))
        }
    }

    private func calculateNutrition(foodId: Int, servingGrams: Double, predictedLabel: String?, confidence: Double?) async -> NutritionCalcHit? {
        var payload: [String: Any] = [
            "food_id": foodId,
            "serving_weight_grams": servingGrams,
            "serving_count": 1.0,
            "save_history": false,
        ]
        if let predictedLabel { payload["predicted_label"] = predictedLabel }
        if let confidence { payload["confidence"] = confidence }
        guard let request = try? client.request("/api/nutrition/calculate", method: "POST", json: payload),
              let json = try? await client.sendJSON(request),
              let id = json.int("food_id"),
              let name = json.string("food_name") else { return nil }
        return NutritionCalcHit(
            foodId: id,
            foodName: name,
            isApproximate: json.bool("is_approximate") ?? false,
            caloriesKcal: json.double("calories_kcal"),
            proteinG: json.double("protein_g"),
            carbsG: json.double("carbohydrates_g"),
            fatG: json.double("fat_g"),
            fiberG: json.double("fiber_g"),
            sugarG: json.double("sugar_g")
        )
    }

    private static func queryVariants(_ seed: String) -> [String] {
        let base = seed.trimmingCharacters(in: .whitespaces)
        guard !base.isEmpty else { return [] }
        var variants = [base]
        if !base.contains(" ") {
            variants += ["\(base) cheese", "cheese \(base)", "\(base) chicken", "homemade \(base)"]
        }
        return variants
    }

    private static let junkWords = [
        "flour", "mix", "cracker", "sauce", "seasoning", "spice",
        "dough", "crust mix", "cheese blend", "supplement",
    ]

    /// Scores food names against one search seed.
    private struct SeedMatcher {
        let q: String
        let qTokens: [String]
        let qWords: [String]
        let queryIsJunk: Bool
        let wordPattern: NSRegularExpression?

        init(_ query: String) {
            let normalized = query.lowercased().trimmingCharacters(in: .whitespaces)
            q = normalized
            qTokens = normalized.split(whereSeparator: { $0.isWhitespace }).map(String.init).filter { $0.count > 2 }
            qWords = normalized.components(separatedBy: " ")
            queryIsJunk = FoodScanApi.junkWords.contains { normalized == $0 || normalized.hasSuffix(" \($0)") }
            wordPattern = try? NSRegularExpression(pattern: "\\b\(NSRegularExpression.escapedPattern(for: normalized))\\b")
        }

        func score(_ name: String) -> Int {
            let n = name.lowercased().trimmingCharacters(in: .whitespaces)
            guard !q.isEmpty, !n.isEmpty else { return 0 }
            // Heavily penalize obvious non-meals unless the query itself is that word.
            if FoodScanApi.junkWords.contains(where: { n.contains($0) }),
               !qWords.contains(where: { $0.count > 3 && n == $0 }),
               !queryIsJunk {
                return 0
            }
            var score = 0
            if n == q { score += 1000 }
            if n.hasPrefix(q) { score += 400 }
            if let wordPattern, wordPattern.firstMatch(in: n, range: NSRange(n.startIndex..., in: n)) != nil { score += 300 }
            if n.contains(q) { score += 120 }
            // Prefer compact product names.
            score += min(max(120 - n.count, -80), 80)
            // Prefer names whose tokens overlap the query's.
            let nTokens = n.split(whereSeparator: { (c: Character) in !((c >= "a" && c <= "z") || (c >= "0" && c <= "9")) })
                .map(String.init)
                .filter { $0.count > 2 }
            score += qTokens.filter { token in nTokens.contains { $0 == token || $0.hasPrefix(token) } }.count * 60
            return score
        }
    }
}
