import Foundation

/// Daily calorie and macro targets for the Nutrition tab.
struct NutritionTargets: Equatable {
    let kcal: Int
    let proteinG: Int
    let carbsG: Int
    let fatG: Int

    /// Before the assessment is done.
    static let `default` = NutritionTargets(kcal: 2000, proteinG: 120, carbsG: 250, fatG: 65)

    /// Targets from the assessment answers. (The Android app also uses the latest logged
    /// weight and the target weight; weight tracking comes to iOS later.)
    static func from(_ profile: AssessmentProfile?) -> NutritionTargets {
        guard let profile else { return .default }
        return from(profile, weightKg: Double(profile.weightKg), targetWeightKg: nil)
    }

    /// Resting energy from the Schofield (WHO/FAO/UNU) equations, which need weight, age and
    /// sex but not height (the app doesn't ask for it). Daily energy adds activity for the
    /// training days: each adds 5% on top of a lightly active 1.2. Weight loss takes 20% off
    /// (at most 750 kcal), muscle gain adds 10%, and under 18s get maintenance only.
    static func from(_ profile: AssessmentProfile, weightKg: Double, targetWeightKg: Double?) -> NutritionTargets {
        let w = min(max(weightKg, 30), 250)
        let male = profile.gender == .male
        let age = profile.age
        let restingKcal: Double
        switch age {
        case ..<18: restingKcal = male ? 17.686 * w + 658.2 : 13.384 * w + 692.6
        case ..<30: restingKcal = male ? 15.057 * w + 692.2 : 14.818 * w + 486.6
        case ..<60: restingKcal = male ? 11.472 * w + 873.1 : 8.126 * w + 845.6
        default: restingKcal = male ? 11.711 * w + 587.7 : 9.082 * w + 658.5
        }
        let maintenance = restingKcal * (1.2 + 0.05 * Double(min(max(profile.daysPerWeek, 0), 7)))

        // A target weight, once set, decides the direction; otherwise the goal does.
        let direction: Int
        if age < 18 {
            direction = 0
        } else if let target = targetWeightKg {
            direction = target < weightKg - 0.5 ? -1 : (target > weightKg + 0.5 ? 1 : 0)
        } else if profile.goal == .loseWeight {
            direction = -1
        } else if profile.goal == .bulks {
            direction = 1
        } else {
            direction = 0
        }

        let floor: Double = male ? 1500 : 1200
        let kcalRaw: Double
        switch direction {
        case -1: kcalRaw = max(maintenance - min(maintenance * 0.2, 750), min(floor, maintenance))
        case 1: kcalRaw = maintenance * 1.1
        default: kcalRaw = maintenance
        }
        let kcal = Int((kcalRaw / 10).rounded()) * 10

        // Protein per kg, counted on the target weight when that is lower.
        let proteinPerKg: Double
        if direction == -1 {
            proteinPerKg = 1.6
        } else if profile.goal == .bulks {
            proteinPerKg = 1.8
        } else if profile.goal == .endurance {
            proteinPerKg = 1.4
        } else {
            proteinPerKg = 1.2
        }
        let proteinWeight = min(w, targetWeightKg ?? w)
        let proteinG = min(proteinPerKg * proteinWeight, Double(kcal) * 0.35 / 4)

        let fatShare: Double
        switch profile.diet {
        case .specialized: fatShare = 0.40 // paleo or keto: more fat, fewer carbs
        case .carbo: fatShare = 0.25
        case .plantBased, .traditional: fatShare = 0.30
        }
        let fatG = Double(kcal) * fatShare / 9
        let carbsG = max((Double(kcal) - proteinG * 4 - fatG * 9) / 4, 50)

        return NutritionTargets(
            kcal: kcal,
            proteinG: Int(proteinG.rounded()),
            carbsG: Int(carbsG.rounded()),
            fatG: Int(fatG.rounded())
        )
    }
}
