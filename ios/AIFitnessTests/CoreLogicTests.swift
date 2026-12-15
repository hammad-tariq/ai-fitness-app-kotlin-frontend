import XCTest
@testable import AIFitness

/// Checks for logic ported from the Android app, so the two apps give the same numbers.
final class CoreLogicTests: XCTestCase {
    private func profile(
        goal: FitnessGoal = .loseWeight,
        gender: Gender = .male,
        age: Int = 32,
        weightKg: Int = 80,
        diet: DietPreference = .traditional,
        daysPerWeek: Int = 3
    ) -> AssessmentProfile {
        AssessmentProfile(
            goal: goal,
            gender: gender,
            age: age,
            weightKg: weightKg,
            experienced: false,
            limitations: [],
            diet: diet,
            daysPerWeek: daysPerWeek,
            sleep: .normal
        )
    }

    func testNutritionTargetsForWeightLoss() {
        // Resting 11.472 * 80 + 873.1 = 1790.86; maintenance x 1.35 = 2417.7;
        // minus 20% = 1934 -> 1930 kcal. Protein 1.6 g/kg, fat 30%, carbs the rest.
        let targets = NutritionTargets.from(profile())
        XCTAssertEqual(targets, NutritionTargets(kcal: 1930, proteinG: 128, carbsG: 210, fatG: 64))
    }

    func testNutritionTargetsWithoutProfile() {
        XCTAssertEqual(NutritionTargets.from(nil), .default)
    }

    func testUnder18GetsMaintenance() {
        let teen = NutritionTargets.from(profile(goal: .loseWeight, age: 16))
        let maintenance = NutritionTargets.from(profile(goal: .justTrying, age: 16))
        XCTAssertEqual(teen.kcal, maintenance.kcal)
    }

    func testProfileNoteIsStripped() {
        let sent = CoachProfileNote.attach("Make me a plan", summary: "goal: lose weight; limitations: [knee]")
        XCTAssertTrue(sent.contains("(knee)"))
        XCTAssertEqual(CoachProfileNote.strip(sent), "Make me a plan")
    }

    func testShortenedProfileNoteIsStripped() {
        XCTAssertEqual(CoachProfileNote.strip("Plan for my goal [My profile, for tail…"), "Plan for my goal")
        XCTAssertEqual(CoachProfileNote.strip("Squats [3 sets]"), "Squats [3 sets]")
    }

    func testCoachPlainText() {
        XCTAssertEqual(CoachText.plain("# Day 1\n* **Squats** 3x10"), "Day 1\nSquats 3x10")
    }

    func testMealTypeFromClock() {
        func at(_ hour: Int) -> MealType {
            let date = Calendar.current.date(bySettingHour: hour, minute: 30, second: 0, of: Date())!
            return MealType.at(date)
        }
        XCTAssertEqual(at(8), .breakfast)
        XCTAssertEqual(at(12), .lunch)
        XCTAssertEqual(at(16), .snack)
        XCTAssertEqual(at(18), .dinner)
        XCTAssertEqual(at(23), .snack)
    }

    func testPlanHasSessions() {
        let plan = WorkoutPlanBuilder.build(profile(goal: .bulks, daysPerWeek: 4))
        XCTAssertFalse(plan.sessions.isEmpty)
    }
}
