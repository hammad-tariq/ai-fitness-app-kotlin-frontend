import Foundation

/// Text for the "Instruction" screen of one exercise (generated from the Android
/// `ExerciseGuides.kt`; keep the two in step).
struct ExerciseGuide {
    let instructions: [String]
    let muscles: [String]
    /// Title and explanation; the title is shown in bold.
    let mistakes: [(String, String)]
    let breathing: [String]
}

enum ExerciseGuides {
    private static let holdBreathing: [String] = [
        "Breathe slowly and steadily through your nose.",
        "Exhale through your mouth to stay relaxed.",
        "Never hold your breath during the hold.",
    ]

    private static let stretchBreathing: [String] = [
        "Inhale deeply as you get into position.",
        "Exhale slowly as you ease deeper into the stretch.",
        "Keep a calm, steady rhythm for the whole exercise.",
    ]

    private static let cardioBreathing: [String] = [
        "Find a steady rhythm: in through the nose, out through the mouth.",
        "Breathe out on the hardest part of each move.",
        "Slow down a little if you can't keep your breathing under control.",
    ]

    private static let guides: [String: ExerciseGuide] = [
        "push_ups": ExerciseGuide(
        instructions: [
            "Start in a high plank with hands slightly wider than shoulder-width.",
            "Keep your body in a straight line from head to heels.",
            "Lower your chest towards the floor by bending your elbows.",
            "Push the floor away to return to the starting position.",
        ],
        muscles: [
            "Pectorals",
            "Triceps",
            "Anterior deltoids",
            "Core",
        ],
        mistakes: [
            ("Sagging hips", "Squeeze your glutes and brace your core to keep a straight line."),
            ("Flaring the elbows", "Keep elbows at about 45 degrees to protect your shoulders."),
            ("Half reps", "Lower until your chest is just above the floor."),
        ],
        breathing: [
            "Inhale as you lower your chest.",
            "Exhale as you push back up.",
            "Keep the rhythm steady for every rep.",
        ]
        ),
        "squats": ExerciseGuide(
        instructions: [
            "Stand with feet shoulder-width apart, toes slightly turned out.",
            "Push your hips back and bend your knees as if sitting in a chair.",
            "Lower until your thighs are parallel to the floor, chest up.",
            "Drive through your heels to stand back up.",
        ],
        muscles: [
            "Quadriceps",
            "Glutes",
            "Hamstrings",
            "Core",
        ],
        mistakes: [
            ("Knees caving in", "Push your knees out in line with your toes."),
            ("Heels lifting", "Keep your weight in your mid-foot and heels."),
            ("Rounding the back", "Keep your chest up and spine neutral."),
        ],
        breathing: [
            "Inhale as you lower down.",
            "Exhale as you drive up.",
            "Brace your core before each rep.",
        ]
        ),
        "lunges": ExerciseGuide(
        instructions: [
            "Stand tall with feet hip-width apart.",
            "Step forward with one leg and lower your hips.",
            "Bend both knees to about 90 degrees, back knee close to the floor.",
            "Push off the front foot to return, then switch legs.",
        ],
        muscles: [
            "Quadriceps",
            "Glutes",
            "Hamstrings",
            "Calves",
        ],
        mistakes: [
            ("Front knee past toes", "Take a long enough step so your knee stays over your ankle."),
            ("Leaning forward", "Keep your torso upright and core tight."),
            ("Short steps", "Use a full stride to work the glutes properly."),
        ],
        breathing: [
            "Inhale as you step and lower.",
            "Exhale as you push back up.",
            "Keep breathing steady when switching legs.",
        ]
        ),
        "burpees": ExerciseGuide(
        instructions: [
            "Stand with feet shoulder-width apart.",
            "Squat down and place your hands on the floor.",
            "Jump your feet back into a plank, then jump them back in.",
            "Explode up into a jump with arms overhead.",
        ],
        muscles: [
            "Full body",
            "Quadriceps",
            "Chest",
            "Shoulders",
        ],
        mistakes: [
            ("Sagging plank", "Keep your core tight when your feet land back."),
            ("Landing hard", "Land softly on the balls of your feet with bent knees."),
            ("Rushing form", "Slow down rather than losing control."),
        ],
        breathing: cardioBreathing
        ),
        "planks": ExerciseGuide(
        instructions: [
            "Place your forearms on the floor, elbows under shoulders.",
            "Extend your legs behind you, resting on your toes.",
            "Keep a straight line from head to heels.",
            "Hold the position while bracing your core.",
        ],
        muscles: [
            "Rectus abdominis",
            "Transverse abdominis",
            "Shoulders",
            "Glutes",
        ],
        mistakes: [
            ("Hips too high", "Lower your hips until your body is in one line."),
            ("Sagging lower back", "Squeeze your glutes and pull your belly button in."),
            ("Looking up", "Keep your neck neutral, eyes on the floor."),
        ],
        breathing: holdBreathing
        ),
        "chest_press": ExerciseGuide(
        instructions: [
            "Sit at a chest press machine with the handles at chest height, or lie on a bench holding dumbbells at chest level.",
            "Plant your feet and keep your back flat against the pad or bench.",
            "Press the handles or weights away until your arms are extended, without locking your elbows.",
            "Return slowly to chest level.",
        ],
        muscles: [
            "Pectorals",
            "Triceps",
            "Anterior deltoids",
        ],
        mistakes: [
            ("Bouncing the weights", "Control the return; don't use momentum."),
            ("Arching the back", "Keep your back and shoulders against the pad or bench."),
            ("Flaring the elbows", "Keep elbows at 45 to 75 degrees from your torso."),
        ],
        breathing: [
            "Inhale as you bring the weight back to your chest.",
            "Exhale as you press.",
            "Don't hold your breath at the top.",
        ]
        ),
        "shoulder_press": ExerciseGuide(
        instructions: [
            "Sit or stand holding dumbbells at shoulder height, palms forward.",
            "Brace your core and keep your back straight.",
            "Press the weights overhead until your arms are extended.",
            "Lower them slowly back to shoulder height.",
        ],
        muscles: [
            "Deltoids",
            "Triceps",
            "Upper trapezius",
        ],
        mistakes: [
            ("Arching the lower back", "Tighten your core and glutes throughout."),
            ("Locking out hard", "Stop just short of locking your elbows."),
            ("Dropping the weights", "Lower slowly with control."),
        ],
        breathing: [
            "Inhale at shoulder height.",
            "Exhale as you press overhead.",
            "Keep breathing steady between reps.",
        ]
        ),
        "bicep_curls": ExerciseGuide(
        instructions: [
            "Stand tall holding dumbbells with palms facing forward.",
            "Keep your elbows close to your sides.",
            "Curl the weights up towards your shoulders.",
            "Lower slowly back to the start.",
        ],
        muscles: [
            "Biceps",
            "Brachialis",
            "Forearms",
        ],
        mistakes: [
            ("Swinging the body", "Keep your torso still and use lighter weights if needed."),
            ("Elbows drifting forward", "Pin your elbows at your sides."),
            ("Dropping fast", "Take two to three seconds to lower each rep."),
        ],
        breathing: [
            "Exhale as you curl up.",
            "Inhale as you lower the weights.",
            "Keep your shoulders relaxed.",
        ]
        ),
        "rows": ExerciseGuide(
        instructions: [
            "Hold dumbbells and hinge forward at the hips, back flat.",
            "Let your arms hang straight below your shoulders.",
            "Pull the weights towards your hips, squeezing your shoulder blades.",
            "Lower slowly until your arms are straight again.",
        ],
        muscles: [
            "Latissimus dorsi",
            "Rhomboids",
            "Rear deltoids",
            "Biceps",
        ],
        mistakes: [
            ("Rounding the back", "Keep your chest up and spine neutral."),
            ("Shrugging", "Pull with your back, not your neck."),
            ("Using momentum", "Pause briefly at the top of each rep."),
        ],
        breathing: [
            "Exhale as you pull up.",
            "Inhale as you lower.",
            "Brace your core before each rep.",
        ]
        ),
        "glute_bridges": ExerciseGuide(
        instructions: [
            "Lie on your back with knees bent and feet flat.",
            "Place your arms by your sides, palms down.",
            "Drive through your heels to lift your hips up.",
            "Squeeze your glutes at the top, then lower slowly.",
        ],
        muscles: [
            "Glutes",
            "Hamstrings",
            "Lower back",
            "Core",
        ],
        mistakes: [
            ("Overarching the back", "Stop when your body forms a straight line from shoulders to knees."),
            ("Pushing through toes", "Keep your weight in your heels."),
            ("Knees falling in", "Keep knees in line with your feet."),
        ],
        breathing: [
            "Exhale as you lift your hips.",
            "Inhale as you lower.",
            "Hold your breath steady, not locked, at the top.",
        ]
        ),
        "calf_raises": ExerciseGuide(
        instructions: [
            "Stand tall with feet hip-width apart.",
            "Rise up onto the balls of your feet as high as you can.",
            "Pause and squeeze your calves at the top.",
            "Lower your heels slowly back down.",
        ],
        muscles: [
            "Gastrocnemius",
            "Soleus",
        ],
        mistakes: [
            ("Bouncing", "Move slowly and pause at the top."),
            ("Rolling ankles", "Keep your weight over the big toe."),
            ("Partial range", "Go all the way up and all the way down."),
        ],
        breathing: [
            "Exhale as you rise.",
            "Inhale as you lower.",
            "Keep a slow, steady pace.",
        ]
        ),
        "step_ups": ExerciseGuide(
        instructions: [
            "Stand facing a sturdy step or bench.",
            "Place one foot fully on the step.",
            "Drive through that heel to step up, bringing the other foot up.",
            "Step back down with control and switch legs.",
        ],
        muscles: [
            "Quadriceps",
            "Glutes",
            "Calves",
        ],
        mistakes: [
            ("Pushing off the back foot", "Let the top leg do the work."),
            ("Step too high", "Choose a height where your knee is at about 90 degrees."),
            ("Leaning forward", "Keep your chest up."),
        ],
        breathing: cardioBreathing
        ),
        "crunches": ExerciseGuide(
        instructions: [
            "Lie on your back with knees bent, feet flat.",
            "Place your hands lightly behind your head.",
            "Curl your shoulders off the floor using your abs.",
            "Lower slowly back down.",
        ],
        muscles: [
            "Rectus abdominis",
            "Obliques",
        ],
        mistakes: [
            ("Pulling on the neck", "Keep your hands light; lift with your abs."),
            ("Coming up too high", "Only lift your shoulder blades off the floor."),
            ("Going too fast", "Control every rep."),
        ],
        breathing: [
            "Exhale as you crunch up.",
            "Inhale as you lower.",
            "Keep your neck relaxed.",
        ]
        ),
        "leg_raises": ExerciseGuide(
        instructions: [
            "Lie flat with legs straight and hands under your hips.",
            "Press your lower back into the floor.",
            "Raise your legs until they point to the ceiling.",
            "Lower slowly without touching the floor.",
        ],
        muscles: [
            "Lower abdominals",
            "Hip flexors",
        ],
        mistakes: [
            ("Arching the back", "Keep your lower back pressed down."),
            ("Swinging the legs", "Lift and lower slowly."),
            ("Bending the knees", "Keep legs straight, or bend slightly if needed."),
        ],
        breathing: [
            "Exhale as you lift your legs.",
            "Inhale as you lower.",
            "Keep your core braced.",
        ]
        ),
        "bicycle_crunches": ExerciseGuide(
        instructions: [
            "Lie on your back, hands behind your head, legs lifted.",
            "Bring one knee towards your chest while extending the other leg.",
            "Rotate to bring the opposite elbow towards the bent knee.",
            "Switch sides in a pedalling motion.",
        ],
        muscles: [
            "Obliques",
            "Rectus abdominis",
            "Hip flexors",
        ],
        mistakes: [
            ("Pulling the neck", "Rotate with your torso, not your arms."),
            ("Rushing", "Slow down and fully rotate each side."),
            ("Lower back lifting", "Keep your back pressed into the floor."),
        ],
        breathing: [
            "Exhale on each twist.",
            "Inhale as you switch sides.",
            "Keep a steady rhythm.",
        ]
        ),
        "dead_bugs": ExerciseGuide(
        instructions: [
            "Lie on your back with arms pointing to the ceiling.",
            "Lift your legs with knees bent at 90 degrees.",
            "Lower your opposite arm and leg towards the floor.",
            "Return and repeat on the other side.",
        ],
        muscles: [
            "Transverse abdominis",
            "Rectus abdominis",
            "Lower back",
        ],
        mistakes: [
            ("Back arching", "Keep your lower back flat on the floor."),
            ("Moving too fast", "Move slowly with control."),
            ("Holding the breath", "Breathe out as your limbs extend."),
        ],
        breathing: [
            "Exhale as you extend arm and leg.",
            "Inhale as you return.",
            "Keep your ribs down.",
        ]
        ),
        "jumping_jacks": ExerciseGuide(
        instructions: [
            "Stand with feet together and arms at your sides.",
            "Jump your feet out while raising your arms overhead.",
            "Jump back to the start.",
            "Keep a quick, steady pace.",
        ],
        muscles: [
            "Full body",
            "Calves",
            "Shoulders",
        ],
        mistakes: [
            ("Landing flat-footed", "Land softly on the balls of your feet."),
            ("Locking knees", "Keep a slight bend in your knees."),
            ("Half arm swings", "Bring your arms fully overhead."),
        ],
        breathing: cardioBreathing
        ),
        "mountain_climbers": ExerciseGuide(
        instructions: [
            "Start in a high plank with hands under shoulders.",
            "Drive one knee towards your chest.",
            "Quickly switch legs, like running in place.",
            "Keep your hips low and core tight.",
        ],
        muscles: [
            "Core",
            "Shoulders",
            "Hip flexors",
            "Quadriceps",
        ],
        mistakes: [
            ("Hips too high", "Keep your body in a straight plank line."),
            ("Bouncing", "Drive knees with control."),
            ("Hands too far forward", "Keep wrists under shoulders."),
        ],
        breathing: cardioBreathing
        ),
        "high_knees": ExerciseGuide(
        instructions: [
            "Stand tall with feet hip-width apart.",
            "Run in place, lifting your knees to hip height.",
            "Pump your arms with each step.",
            "Stay light on the balls of your feet.",
        ],
        muscles: [
            "Quadriceps",
            "Hip flexors",
            "Calves",
            "Core",
        ],
        mistakes: [
            ("Leaning back", "Keep your chest tall and core tight."),
            ("Low knees", "Aim for hip height on every step."),
            ("Heavy landing", "Stay light and quick."),
        ],
        breathing: cardioBreathing
        ),
        "bench_press": ExerciseGuide(
        instructions: [
            "Lie flat on the bench with your feet flat on the floor. Grip the barbell slightly wider than shoulder-width.",
            "Carefully unrack the barbell and hold it over your chest with your arms fully extended.",
            "Lower the bar slowly to your mid-chest, elbows at about 45 to 75 degrees to your torso.",
            "Press the bar back up, keeping your feet, hips, and upper back firmly planted.",
        ],
        muscles: [
            "Pectorals",
            "Triceps",
            "Anterior deltoids",
        ],
        mistakes: [
            ("Flaring the elbows", "Keep your elbows tucked at about 45 to 75 degrees to protect your shoulders."),
            ("Lifting the hips off the bench", "Keep your glutes and upper back on the bench for stability."),
            ("Bouncing the bar off the chest", "Control the descent and pause briefly instead of using momentum."),
        ],
        breathing: [
            "Take a deep breath in through your nose as you lower the bar.",
            "Exhale forcefully through your mouth as you press up.",
            "Keep your breath controlled; don't hold it too long.",
            "Maintain a steady breathing pattern for the whole set.",
        ]
        ),
        "deadlifts": ExerciseGuide(
        instructions: [
            "Stand with feet hip-width apart, bar over mid-foot.",
            "Hinge at the hips and grip the bar just outside your legs.",
            "Brace your core and drive through your heels to stand up.",
            "Lower the bar by pushing your hips back, keeping it close to your legs.",
        ],
        muscles: [
            "Hamstrings",
            "Glutes",
            "Lower back",
            "Trapezius",
        ],
        mistakes: [
            ("Rounding the back", "Keep your chest up and spine neutral."),
            ("Bar drifting forward", "Keep the bar close to your shins and thighs."),
            ("Jerking the bar", "Take the slack out before you lift."),
        ],
        breathing: [
            "Take a big breath and brace before lifting.",
            "Exhale at the top.",
            "Breathe in again before lowering.",
        ]
        ),
        "overhead_press": ExerciseGuide(
        instructions: [
            "Stand holding a bar at shoulder height, hands just wider than shoulders.",
            "Brace your core and squeeze your glutes.",
            "Press the bar straight overhead, moving your head back slightly.",
            "Lower the bar under control to your shoulders.",
        ],
        muscles: [
            "Deltoids",
            "Triceps",
            "Upper chest",
            "Core",
        ],
        mistakes: [
            ("Leaning back", "Keep your ribs down and glutes tight."),
            ("Pressing forward", "Press in a straight line over your mid-foot."),
            ("Flared elbows", "Keep elbows slightly in front of the bar."),
        ],
        breathing: [
            "Inhale and brace at the bottom.",
            "Exhale as you press overhead.",
            "Reset your breath every rep.",
        ]
        ),
        "cat_cow": ExerciseGuide(
        instructions: [
            "Start on hands and knees, wrists under shoulders.",
            "Inhale, drop your belly and lift your chest (cow).",
            "Exhale, round your spine and tuck your chin (cat).",
            "Flow slowly between the two positions.",
        ],
        muscles: [
            "Spine",
            "Lower back",
            "Core",
            "Neck",
        ],
        mistakes: [
            ("Moving too fast", "Match each movement to a slow breath."),
            ("Only moving the neck", "Move through your whole spine."),
            ("Locked elbows", "Keep a soft bend in your arms."),
        ],
        breathing: stretchBreathing
        ),
        "childs_pose": ExerciseGuide(
        instructions: [
            "Kneel with big toes touching and knees apart.",
            "Sit your hips back towards your heels.",
            "Walk your hands forward and lower your chest.",
            "Rest your forehead on the floor and relax.",
        ],
        muscles: [
            "Lower back",
            "Lats",
            "Hips",
            "Shoulders",
        ],
        mistakes: [
            ("Forcing the stretch", "Only go as low as feels comfortable."),
            ("Tense shoulders", "Let your shoulders melt away from your ears."),
            ("Holding the breath", "Breathe into your back."),
        ],
        breathing: stretchBreathing
        ),
        "downward_dog": ExerciseGuide(
        instructions: [
            "Start on hands and knees.",
            "Tuck your toes and lift your hips up and back.",
            "Straighten your legs and press your heels towards the floor.",
            "Keep your arms straight and head between your arms.",
        ],
        muscles: [
            "Hamstrings",
            "Calves",
            "Shoulders",
            "Back",
        ],
        mistakes: [
            ("Rounded back", "Bend your knees slightly to lengthen your spine."),
            ("Weight in wrists", "Press through your whole palm and fingers."),
            ("Shrugged shoulders", "Draw your shoulders away from your ears."),
        ],
        breathing: stretchBreathing
        ),
        "hip_stretches": ExerciseGuide(
        instructions: [
            "Kneel on one knee with the other foot in front.",
            "Shift your hips forward until you feel a stretch.",
            "Keep your torso upright.",
            "Hold, then switch sides.",
        ],
        muscles: [
            "Hip flexors",
            "Glutes",
            "Quadriceps",
        ],
        mistakes: [
            ("Arching the back", "Tuck your pelvis slightly."),
            ("Bouncing", "Hold the stretch still."),
            ("Knee pain", "Use a cushion under your back knee."),
        ],
        breathing: stretchBreathing
        ),
        "gentle_stretches": ExerciseGuide(
        instructions: [
            "Stand tall and roll your shoulders slowly.",
            "Reach your arms overhead and lean side to side.",
            "Gently stretch your neck, arms and legs.",
            "Hold each stretch for a few breaths.",
        ],
        muscles: [
            "Full body",
        ],
        mistakes: [
            ("Stretching cold muscles hard", "Keep it gentle and gradual."),
            ("Bouncing", "Hold each stretch steady."),
            ("Holding the breath", "Breathe slowly throughout."),
        ],
        breathing: stretchBreathing
        ),
        "mobility_drills": ExerciseGuide(
        instructions: [
            "Make slow arm circles forwards and backwards.",
            "Do hip circles with hands on your hips.",
            "Swing each leg forward and back with control.",
            "Finish with gentle torso twists.",
        ],
        muscles: [
            "Shoulders",
            "Hips",
            "Spine",
        ],
        mistakes: [
            ("Moving too fast", "Use slow, controlled movements."),
            ("Small range", "Gradually increase your range of motion."),
            ("Forcing joints", "Stay within a pain-free range."),
        ],
        breathing: stretchBreathing
        ),
        "breathing": ExerciseGuide(
        instructions: [
            "Sit or lie down comfortably.",
            "Place one hand on your chest and one on your belly.",
            "Breathe in through your nose for four counts, filling your belly.",
            "Breathe out slowly through your mouth for six counts.",
        ],
        muscles: [
            "Diaphragm",
            "Core",
        ],
        mistakes: [
            ("Chest breathing", "Let your belly rise, not your shoulders."),
            ("Rushing", "Make each exhale longer than the inhale."),
            ("Tension", "Relax your jaw and shoulders."),
        ],
        breathing: [
            "Inhale for four counts.",
            "Hold gently for one count.",
            "Exhale for six counts.",
        ]
        ),
    ]

    static func guide(for exercise: Exercise) -> ExerciseGuide {
        guides[exercise.id] ?? ExerciseGuide(
            instructions: ["Move with control through the full range of motion."],
            muscles: exercise.focusAreas.map(\.label),
            mistakes: [],
            breathing: cardioBreathing
        )
    }
}
