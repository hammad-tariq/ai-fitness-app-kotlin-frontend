import Foundation

struct FoodScanMacros: Equatable {
    var proteinG: Double?
    var carbsG: Double?
    var fatG: Double?
    var fiberG: Double?
    var sugarG: Double?

    init(proteinG: Double? = nil, carbsG: Double? = nil, fatG: Double? = nil, fiberG: Double? = nil, sugarG: Double? = nil) {
        self.proteinG = proteinG
        self.carbsG = carbsG
        self.fatG = fatG
        self.fiberG = fiberG
        self.sugarG = sugarG
    }

    init(json: JSONObject?) {
        proteinG = json?.double("protein_g")
        carbsG = json?.double("carbs_g")
        fatG = json?.double("fat_g")
        fiberG = json?.double("fiber_g")
        sugarG = json?.double("sugar_g")
    }

    var isEmpty: Bool { proteinG == nil && carbsG == nil && fatG == nil && fiberG == nil }
}

struct FoodScanItem: Equatable, Identifiable {
    let id = UUID()
    var name: String
    var foodId: Int?
    var label: String?
    var confidence: Double?
    var grams: Double
    var kcal: Double
    var proteinG: Double?
    var carbsG: Double?
    var fatG: Double?
    var fiberG: Double?

    init(name: String, foodId: Int? = nil, label: String? = nil, confidence: Double? = nil, grams: Double, kcal: Double,
         proteinG: Double? = nil, carbsG: Double? = nil, fatG: Double? = nil, fiberG: Double? = nil) {
        self.name = name
        self.foodId = foodId
        self.label = label
        self.confidence = confidence
        self.grams = grams
        self.kcal = kcal
        self.proteinG = proteinG
        self.carbsG = carbsG
        self.fatG = fatG
        self.fiberG = fiberG
    }

    init(json: JSONObject) {
        self.init(
            name: json.string("name") ?? "",
            foodId: json.int("food_id"),
            label: json.string("label"),
            confidence: json.double("confidence"),
            grams: json.double("grams") ?? 0,
            kcal: json.double("kcal") ?? 0,
            proteinG: json.double("protein_g"),
            carbsG: json.double("carbs_g"),
            fatG: json.double("fat_g"),
            fiberG: json.double("fiber_g")
        )
    }

    static func == (a: FoodScanItem, b: FoodScanItem) -> Bool {
        a.name == b.name && a.foodId == b.foodId && a.grams == b.grams && a.kcal == b.kcal
    }
}

struct FoodScanAnalyzeResult: Equatable {
    var title: String
    var tag: String?
    var servings: Double
    var totalGrams: Double
    var totalKcal: Double
    var macros: FoodScanMacros
    var items: [FoodScanItem]
    var predictedLabel: String?
    var confidence: Double?
    var suggestedMealType: String
    var disclaimer: String?

    /// False when no calories were found: such a result must not be logged as 0 kcal.
    var hasNutrition: Bool { totalKcal > 0 }

    init(json: JSONObject) {
        title = json.string("title") ?? ""
        tag = json.string("tag")
        servings = json.double("servings") ?? 1
        totalGrams = json.double("total_grams") ?? 0
        totalKcal = json.double("total_kcal") ?? 0
        macros = FoodScanMacros(json: json.object("macros"))
        items = json.array("items").map(FoodScanItem.init(json:))
        predictedLabel = json.string("predicted_label")
        confidence = json.double("confidence")
        suggestedMealType = json.string("suggested_meal_type") ?? "snack"
        disclaimer = json.string("disclaimer")
    }
}

struct FoodScanLogSummary: Identifiable, Equatable {
    let id: Int
    let title: String
    let mealType: String
    let mealTypeLabel: String
    let loggedAt: String
    let timeDisplay: String
    let totalKcal: Double
    let thumbnailURL: URL?

    init(json: JSONObject) {
        id = json.int("id") ?? 0
        title = json.string("title") ?? ""
        mealType = json.string("meal_type") ?? "snack"
        mealTypeLabel = json.string("meal_type_label") ?? "Snack"
        loggedAt = json.string("logged_at") ?? ""
        timeDisplay = json.string("time_display") ?? ""
        totalKcal = json.double("total_kcal") ?? 0
        thumbnailURL = json.string("thumbnail_url").flatMap(URL.init(string:))
    }

    /// When it was logged, on the phone's clock (e.g. "9:36 PM"); the server's `timeDisplay` is UTC.
    var localTime: String {
        guard let date = ServerTime.parse(loggedAt) else { return timeDisplay }
        return Self.timeFormatter.string(from: date)
    }

    /// "Snack • 4:38 PM"
    var meta: String {
        let type = mealTypeLabel.isEmpty ? mealType.capitalized : mealTypeLabel
        let time = localTime.isEmpty ? "—" : localTime
        return "\(type) • \(time)"
    }

    private static let timeFormatter: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US")
        f.dateFormat = "h:mm a"
        return f
    }()
}

/// A logged scan with its macros and foods (GET /api/food-scans/logs/{id}).
struct FoodScanLogDetail: Equatable {
    let id: Int
    let macros: FoodScanMacros
    let items: [FoodScanItem]
}

/// What the scans logged on one day add up to. Macros of a scan that couldn't be loaded count as 0.
struct ScanDayTotals: Equatable {
    var count = 0
    var kcal: Double = 0
    var proteinG: Double = 0
    var carbsG: Double = 0
    var fatG: Double = 0
}

/// The meal for a time on the phone's clock: breakfast 5-11, lunch 11-16, dinner 17-22,
/// a snack otherwise. The server can't do this: it doesn't know the time zone.
enum MealType: String {
    case breakfast, lunch, snack, dinner

    static func at(_ date: Date = Date()) -> MealType {
        switch Calendar.current.component(.hour, from: date) {
        case 5...10: return .breakfast
        case 11...15: return .lunch
        case 17...21: return .dinner
        default: return .snack
        }
    }
}
