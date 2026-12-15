import Foundation

enum FitnessGoal: String, CaseIterable, Codable {
    case loseWeight = "LoseWeight"
    case aiCoach = "AiCoach"
    case bulks = "Bulks"
    case endurance = "Endurance"
    case justTrying = "JustTrying"

    var title: String {
        switch self {
        case .loseWeight: return "I want to lose weight"
        case .aiCoach: return "I want to try the AI Coach"
        case .bulks: return "I want to build muscle"
        case .endurance: return "I want to build endurance"
        case .justTrying: return "Just trying out the app! 👍"
        }
    }

    var icon: String {
        switch self {
        case .loseWeight: return "ic_scale"
        case .aiCoach: return "ic_robot"
        case .bulks: return "ic_dumbbell"
        case .endurance: return "ic_pulse"
        case .justTrying: return "ic_phone"
        }
    }
}

enum Gender: String, CaseIterable, Codable {
    case male = "Male"
    case female = "Female"

    var title: String { rawValue }
    var icon: String { self == .male ? "ic_male" : "ic_female" }
    var image: String { self == .male ? "male" : "female" }
}

enum DietPreference: String, CaseIterable, Codable {
    case plantBased = "PlantBased"
    case traditional = "Traditional"
    case specialized = "Specialized"
    case carbo = "Carbo"

    var title: String {
        switch self {
        case .plantBased: return "Plant Based"
        case .traditional: return "Traditional"
        case .specialized: return "Specialized"
        case .carbo: return "High Carb"
        }
    }

    var subtitle: String {
        switch self {
        case .plantBased: return "Vegan or vegetarian"
        case .traditional: return "A bit of everything"
        case .specialized: return "Paleo, keto and similar"
        case .carbo: return "Bread, rice, pasta"
        }
    }

    var icon: String {
        switch self {
        case .plantBased: return "ic_diet_leaf"
        case .traditional: return "ic_diet_apple"
        case .specialized: return "ic_diet_fork"
        case .carbo: return "ic_diet_bread"
        }
    }
}

enum SleepQuality: String, CaseIterable, Codable {
    case excellent = "Excellent"
    case great = "Great"
    case normal = "Normal"
    case bad = "Bad"
    case insomniac = "Insomniac"

    var title: String { rawValue }

    var hours: String {
        switch self {
        case .excellent: return ">8 hours"
        case .great: return "7-8 hours"
        case .normal: return "6-7 hours"
        case .bad: return "4-6 hours"
        case .insomniac: return "<4 hours"
        }
    }

    /// Face icons; the Android file for "excellent" is spelt `excelent`.
    var icon: String {
        switch self {
        case .excellent: return "excelent"
        case .great: return "great"
        case .normal: return "normal"
        case .bad: return "bad"
        case .insomniac: return "insomniac"
        }
    }
}

/// Answers from the assessment screens.
struct AssessmentProfile: Codable, Equatable {
    var goal: FitnessGoal
    var gender: Gender
    var age: Int
    var weightKg: Int
    var experienced: Bool
    var limitations: [String]
    var diet: DietPreference
    var daysPerWeek: Int
    var sleep: SleepQuality
    /// Day the plan was created (epoch day), used for the week number.
    var createdEpochDay: Int = DayMath.todayEpochDay()
}

/// Saves the assessment answers and which plan sessions were finished each week
/// (Android: `WorkoutPlanStore`).
enum ProfileStore {
    private static let profileKey = "assessment_profile"
    private static let completedKey = "plan_completed"

    static func loadProfile() -> AssessmentProfile? {
        guard let data = UserDefaults.standard.data(forKey: profileKey) else { return nil }
        return try? JSONDecoder().decode(AssessmentProfile.self, from: data)
    }

    static func saveProfile(_ profile: AssessmentProfile) {
        if let data = try? JSONEncoder().encode(profile) {
            UserDefaults.standard.set(data, forKey: profileKey)
        }
        // A new plan starts with a clean week.
        UserDefaults.standard.removeObject(forKey: completedKey)
    }

    static func clearProfile() {
        UserDefaults.standard.removeObject(forKey: profileKey)
        UserDefaults.standard.removeObject(forKey: completedKey)
    }

    /// Monday of the current week, as epoch day.
    static func currentWeekStart() -> Int {
        DayMath.monday(of: DayMath.todayEpochDay())
    }

    /// Plan week number, 1 = the week the assessment was done.
    static func weekNumber(_ profile: AssessmentProfile) -> Int {
        max(1, (currentWeekStart() - DayMath.monday(of: profile.createdEpochDay)) / 7 + 1)
    }

    /// Session indexes finished in the current week.
    static func completedThisWeek() -> Set<Int> {
        let prefix = "\(currentWeekStart()):"
        return Set(completed().compactMap { entry -> Int? in
            guard entry.hasPrefix(prefix) else { return nil }
            return Int(entry.dropFirst(prefix.count))
        })
    }

    @discardableResult
    static func markCompleted(_ sessionIndex: Int) -> Set<Int> {
        let week = currentWeekStart()
        // Keep only the last few weeks.
        var kept = completed().filter { entry in
            let start = Int(entry.split(separator: ":").first ?? "") ?? 0
            return start >= week - 28
        }
        kept.insert("\(week):\(sessionIndex)")
        UserDefaults.standard.set(Array(kept), forKey: completedKey)
        return completedThisWeek()
    }

    private static func completed() -> Set<String> {
        Set(UserDefaults.standard.stringArray(forKey: completedKey) ?? [])
    }
}
