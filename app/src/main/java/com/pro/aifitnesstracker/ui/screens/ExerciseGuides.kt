package com.pro.aifitnesstracker.ui.screens

/** Text for the "Instruction" screen of one exercise. */
data class ExerciseGuide(
    val instructions: List<String>,
    val muscles: List<String>,
    /** Title to explanation, title is shown in bold. */
    val mistakes: List<Pair<String, String>>,
    val breathing: List<String>
)

private fun guide(
    instructions: List<String>,
    muscles: List<String>,
    mistakes: List<Pair<String, String>>,
    breathing: List<String>
) = ExerciseGuide(instructions, muscles, mistakes, breathing)

private val holdBreathing = listOf(
    "Breathe slowly and steadily through your nose.",
    "Exhale through your mouth to stay relaxed.",
    "Never hold your breath during the hold."
)

private val stretchBreathing = listOf(
    "Inhale deeply as you get into position.",
    "Exhale slowly as you ease deeper into the stretch.",
    "Keep a calm, steady rhythm for the whole exercise."
)

private val cardioBreathing = listOf(
    "Find a steady rhythm: in through the nose, out through the mouth.",
    "Breathe out on the hardest part of each move.",
    "Slow down a little if you can't keep your breathing under control."
)

object ExerciseGuides {
    private val guides: Map<String, ExerciseGuide> = mapOf(
        "push_ups" to guide(
            listOf(
                "Start in a high plank with hands slightly wider than shoulder-width.",
                "Keep your body in a straight line from head to heels.",
                "Lower your chest towards the floor by bending your elbows.",
                "Push the floor away to return to the starting position."
            ),
            listOf("Pectorals", "Triceps", "Anterior deltoids", "Core"),
            listOf(
                "Sagging hips" to "Squeeze your glutes and brace your core to keep a straight line.",
                "Flaring the elbows" to "Keep elbows at about 45 degrees to protect your shoulders.",
                "Half reps" to "Lower until your chest is just above the floor."
            ),
            listOf(
                "Inhale as you lower your chest.",
                "Exhale as you push back up.",
                "Keep the rhythm steady for every rep."
            )
        ),
        "squats" to guide(
            listOf(
                "Stand with feet shoulder-width apart, toes slightly turned out.",
                "Push your hips back and bend your knees as if sitting in a chair.",
                "Lower until your thighs are parallel to the floor, chest up.",
                "Drive through your heels to stand back up."
            ),
            listOf("Quadriceps", "Glutes", "Hamstrings", "Core"),
            listOf(
                "Knees caving in" to "Push your knees out in line with your toes.",
                "Heels lifting" to "Keep your weight in your mid-foot and heels.",
                "Rounding the back" to "Keep your chest up and spine neutral."
            ),
            listOf(
                "Inhale as you lower down.",
                "Exhale as you drive up.",
                "Brace your core before each rep."
            )
        ),
        "lunges" to guide(
            listOf(
                "Stand tall with feet hip-width apart.",
                "Step forward with one leg and lower your hips.",
                "Bend both knees to about 90 degrees, back knee close to the floor.",
                "Push off the front foot to return, then switch legs."
            ),
            listOf("Quadriceps", "Glutes", "Hamstrings", "Calves"),
            listOf(
                "Front knee past toes" to "Take a long enough step so your knee stays over your ankle.",
                "Leaning forward" to "Keep your torso upright and core tight.",
                "Short steps" to "Use a full stride to work the glutes properly."
            ),
            listOf(
                "Inhale as you step and lower.",
                "Exhale as you push back up.",
                "Keep breathing steady when switching legs."
            )
        ),
        "burpees" to guide(
            listOf(
                "Stand with feet shoulder-width apart.",
                "Squat down and place your hands on the floor.",
                "Jump your feet back into a plank, then jump them back in.",
                "Explode up into a jump with arms overhead."
            ),
            listOf("Full body", "Quadriceps", "Chest", "Shoulders"),
            listOf(
                "Sagging plank" to "Keep your core tight when your feet land back.",
                "Landing hard" to "Land softly on the balls of your feet with bent knees.",
                "Rushing form" to "Slow down rather than losing control."
            ),
            cardioBreathing
        ),
        "planks" to guide(
            listOf(
                "Place your forearms on the floor, elbows under shoulders.",
                "Extend your legs behind you, resting on your toes.",
                "Keep a straight line from head to heels.",
                "Hold the position while bracing your core."
            ),
            listOf("Rectus abdominis", "Transverse abdominis", "Shoulders", "Glutes"),
            listOf(
                "Hips too high" to "Lower your hips until your body is in one line.",
                "Sagging lower back" to "Squeeze your glutes and pull your belly button in.",
                "Looking up" to "Keep your neck neutral, eyes on the floor."
            ),
            holdBreathing
        ),
        "chest_press" to guide(
            listOf(
                "Sit at a chest press machine with the handles at chest height, or lie on a bench holding dumbbells at chest level.",
                "Plant your feet and keep your back flat against the pad or bench.",
                "Press the handles or weights away until your arms are extended, without locking your elbows.",
                "Return slowly to chest level."
            ),
            listOf("Pectorals", "Triceps", "Anterior deltoids"),
            listOf(
                "Bouncing the weights" to "Control the return; don't use momentum.",
                "Arching the back" to "Keep your back and shoulders against the pad or bench.",
                "Flaring the elbows" to "Keep elbows at 45 to 75 degrees from your torso."
            ),
            listOf(
                "Inhale as you bring the weight back to your chest.",
                "Exhale as you press.",
                "Don't hold your breath at the top."
            )
        ),
        "shoulder_press" to guide(
            listOf(
                "Sit or stand holding dumbbells at shoulder height, palms forward.",
                "Brace your core and keep your back straight.",
                "Press the weights overhead until your arms are extended.",
                "Lower them slowly back to shoulder height."
            ),
            listOf("Deltoids", "Triceps", "Upper trapezius"),
            listOf(
                "Arching the lower back" to "Tighten your core and glutes throughout.",
                "Locking out hard" to "Stop just short of locking your elbows.",
                "Dropping the weights" to "Lower slowly with control."
            ),
            listOf(
                "Inhale at shoulder height.",
                "Exhale as you press overhead.",
                "Keep breathing steady between reps."
            )
        ),
        "bicep_curls" to guide(
            listOf(
                "Stand tall holding dumbbells with palms facing forward.",
                "Keep your elbows close to your sides.",
                "Curl the weights up towards your shoulders.",
                "Lower slowly back to the start."
            ),
            listOf("Biceps", "Brachialis", "Forearms"),
            listOf(
                "Swinging the body" to "Keep your torso still and use lighter weights if needed.",
                "Elbows drifting forward" to "Pin your elbows at your sides.",
                "Dropping fast" to "Take two to three seconds to lower each rep."
            ),
            listOf(
                "Exhale as you curl up.",
                "Inhale as you lower the weights.",
                "Keep your shoulders relaxed."
            )
        ),
        "rows" to guide(
            listOf(
                "Hold dumbbells and hinge forward at the hips, back flat.",
                "Let your arms hang straight below your shoulders.",
                "Pull the weights towards your hips, squeezing your shoulder blades.",
                "Lower slowly until your arms are straight again."
            ),
            listOf("Latissimus dorsi", "Rhomboids", "Rear deltoids", "Biceps"),
            listOf(
                "Rounding the back" to "Keep your chest up and spine neutral.",
                "Shrugging" to "Pull with your back, not your neck.",
                "Using momentum" to "Pause briefly at the top of each rep."
            ),
            listOf(
                "Exhale as you pull up.",
                "Inhale as you lower.",
                "Brace your core before each rep."
            )
        ),
        "glute_bridges" to guide(
            listOf(
                "Lie on your back with knees bent and feet flat.",
                "Place your arms by your sides, palms down.",
                "Drive through your heels to lift your hips up.",
                "Squeeze your glutes at the top, then lower slowly."
            ),
            listOf("Glutes", "Hamstrings", "Lower back", "Core"),
            listOf(
                "Overarching the back" to "Stop when your body forms a straight line from shoulders to knees.",
                "Pushing through toes" to "Keep your weight in your heels.",
                "Knees falling in" to "Keep knees in line with your feet."
            ),
            listOf(
                "Exhale as you lift your hips.",
                "Inhale as you lower.",
                "Hold your breath steady, not locked, at the top."
            )
        ),
        "calf_raises" to guide(
            listOf(
                "Stand tall with feet hip-width apart.",
                "Rise up onto the balls of your feet as high as you can.",
                "Pause and squeeze your calves at the top.",
                "Lower your heels slowly back down."
            ),
            listOf("Gastrocnemius", "Soleus"),
            listOf(
                "Bouncing" to "Move slowly and pause at the top.",
                "Rolling ankles" to "Keep your weight over the big toe.",
                "Partial range" to "Go all the way up and all the way down."
            ),
            listOf(
                "Exhale as you rise.",
                "Inhale as you lower.",
                "Keep a slow, steady pace."
            )
        ),
        "step_ups" to guide(
            listOf(
                "Stand facing a sturdy step or bench.",
                "Place one foot fully on the step.",
                "Drive through that heel to step up, bringing the other foot up.",
                "Step back down with control and switch legs."
            ),
            listOf("Quadriceps", "Glutes", "Calves"),
            listOf(
                "Pushing off the back foot" to "Let the top leg do the work.",
                "Step too high" to "Choose a height where your knee is at about 90 degrees.",
                "Leaning forward" to "Keep your chest up."
            ),
            cardioBreathing
        ),
        "crunches" to guide(
            listOf(
                "Lie on your back with knees bent, feet flat.",
                "Place your hands lightly behind your head.",
                "Curl your shoulders off the floor using your abs.",
                "Lower slowly back down."
            ),
            listOf("Rectus abdominis", "Obliques"),
            listOf(
                "Pulling on the neck" to "Keep your hands light; lift with your abs.",
                "Coming up too high" to "Only lift your shoulder blades off the floor.",
                "Going too fast" to "Control every rep."
            ),
            listOf(
                "Exhale as you crunch up.",
                "Inhale as you lower.",
                "Keep your neck relaxed."
            )
        ),
        "leg_raises" to guide(
            listOf(
                "Lie flat with legs straight and hands under your hips.",
                "Press your lower back into the floor.",
                "Raise your legs until they point to the ceiling.",
                "Lower slowly without touching the floor."
            ),
            listOf("Lower abdominals", "Hip flexors"),
            listOf(
                "Arching the back" to "Keep your lower back pressed down.",
                "Swinging the legs" to "Lift and lower slowly.",
                "Bending the knees" to "Keep legs straight, or bend slightly if needed."
            ),
            listOf(
                "Exhale as you lift your legs.",
                "Inhale as you lower.",
                "Keep your core braced."
            )
        ),
        "bicycle_crunches" to guide(
            listOf(
                "Lie on your back, hands behind your head, legs lifted.",
                "Bring one knee towards your chest while extending the other leg.",
                "Rotate to bring the opposite elbow towards the bent knee.",
                "Switch sides in a pedalling motion."
            ),
            listOf("Obliques", "Rectus abdominis", "Hip flexors"),
            listOf(
                "Pulling the neck" to "Rotate with your torso, not your arms.",
                "Rushing" to "Slow down and fully rotate each side.",
                "Lower back lifting" to "Keep your back pressed into the floor."
            ),
            listOf(
                "Exhale on each twist.",
                "Inhale as you switch sides.",
                "Keep a steady rhythm."
            )
        ),
        "dead_bugs" to guide(
            listOf(
                "Lie on your back with arms pointing to the ceiling.",
                "Lift your legs with knees bent at 90 degrees.",
                "Lower your opposite arm and leg towards the floor.",
                "Return and repeat on the other side."
            ),
            listOf("Transverse abdominis", "Rectus abdominis", "Lower back"),
            listOf(
                "Back arching" to "Keep your lower back flat on the floor.",
                "Moving too fast" to "Move slowly with control.",
                "Holding the breath" to "Breathe out as your limbs extend."
            ),
            listOf(
                "Exhale as you extend arm and leg.",
                "Inhale as you return.",
                "Keep your ribs down."
            )
        ),
        "jumping_jacks" to guide(
            listOf(
                "Stand with feet together and arms at your sides.",
                "Jump your feet out while raising your arms overhead.",
                "Jump back to the start.",
                "Keep a quick, steady pace."
            ),
            listOf("Full body", "Calves", "Shoulders"),
            listOf(
                "Landing flat-footed" to "Land softly on the balls of your feet.",
                "Locking knees" to "Keep a slight bend in your knees.",
                "Half arm swings" to "Bring your arms fully overhead."
            ),
            cardioBreathing
        ),
        "mountain_climbers" to guide(
            listOf(
                "Start in a high plank with hands under shoulders.",
                "Drive one knee towards your chest.",
                "Quickly switch legs, like running in place.",
                "Keep your hips low and core tight."
            ),
            listOf("Core", "Shoulders", "Hip flexors", "Quadriceps"),
            listOf(
                "Hips too high" to "Keep your body in a straight plank line.",
                "Bouncing" to "Drive knees with control.",
                "Hands too far forward" to "Keep wrists under shoulders."
            ),
            cardioBreathing
        ),
        "high_knees" to guide(
            listOf(
                "Stand tall with feet hip-width apart.",
                "Run in place, lifting your knees to hip height.",
                "Pump your arms with each step.",
                "Stay light on the balls of your feet."
            ),
            listOf("Quadriceps", "Hip flexors", "Calves", "Core"),
            listOf(
                "Leaning back" to "Keep your chest tall and core tight.",
                "Low knees" to "Aim for hip height on every step.",
                "Heavy landing" to "Stay light and quick."
            ),
            cardioBreathing
        ),
        "bench_press" to guide(
            listOf(
                "Lie flat on the bench with your feet flat on the floor. Grip the barbell slightly wider than shoulder-width.",
                "Carefully unrack the barbell and hold it over your chest with your arms fully extended.",
                "Lower the bar slowly to your mid-chest, elbows at about 45 to 75 degrees to your torso.",
                "Press the bar back up, keeping your feet, hips, and upper back firmly planted."
            ),
            listOf("Pectorals", "Triceps", "Anterior deltoids"),
            listOf(
                "Flaring the elbows" to "Keep your elbows tucked at about 45 to 75 degrees to protect your shoulders.",
                "Lifting the hips off the bench" to "Keep your glutes and upper back on the bench for stability.",
                "Bouncing the bar off the chest" to "Control the descent and pause briefly instead of using momentum."
            ),
            listOf(
                "Take a deep breath in through your nose as you lower the bar.",
                "Exhale forcefully through your mouth as you press up.",
                "Keep your breath controlled; don't hold it too long.",
                "Maintain a steady breathing pattern for the whole set."
            )
        ),
        "deadlifts" to guide(
            listOf(
                "Stand with feet hip-width apart, bar over mid-foot.",
                "Hinge at the hips and grip the bar just outside your legs.",
                "Brace your core and drive through your heels to stand up.",
                "Lower the bar by pushing your hips back, keeping it close to your legs."
            ),
            listOf("Hamstrings", "Glutes", "Lower back", "Trapezius"),
            listOf(
                "Rounding the back" to "Keep your chest up and spine neutral.",
                "Bar drifting forward" to "Keep the bar close to your shins and thighs.",
                "Jerking the bar" to "Take the slack out before you lift."
            ),
            listOf(
                "Take a big breath and brace before lifting.",
                "Exhale at the top.",
                "Breathe in again before lowering."
            )
        ),
        "overhead_press" to guide(
            listOf(
                "Stand holding a bar at shoulder height, hands just wider than shoulders.",
                "Brace your core and squeeze your glutes.",
                "Press the bar straight overhead, moving your head back slightly.",
                "Lower the bar under control to your shoulders."
            ),
            listOf("Deltoids", "Triceps", "Upper chest", "Core"),
            listOf(
                "Leaning back" to "Keep your ribs down and glutes tight.",
                "Pressing forward" to "Press in a straight line over your mid-foot.",
                "Flared elbows" to "Keep elbows slightly in front of the bar."
            ),
            listOf(
                "Inhale and brace at the bottom.",
                "Exhale as you press overhead.",
                "Reset your breath every rep."
            )
        ),
        "cat_cow" to guide(
            listOf(
                "Start on hands and knees, wrists under shoulders.",
                "Inhale, drop your belly and lift your chest (cow).",
                "Exhale, round your spine and tuck your chin (cat).",
                "Flow slowly between the two positions."
            ),
            listOf("Spine", "Lower back", "Core", "Neck"),
            listOf(
                "Moving too fast" to "Match each movement to a slow breath.",
                "Only moving the neck" to "Move through your whole spine.",
                "Locked elbows" to "Keep a soft bend in your arms."
            ),
            stretchBreathing
        ),
        "childs_pose" to guide(
            listOf(
                "Kneel with big toes touching and knees apart.",
                "Sit your hips back towards your heels.",
                "Walk your hands forward and lower your chest.",
                "Rest your forehead on the floor and relax."
            ),
            listOf("Lower back", "Lats", "Hips", "Shoulders"),
            listOf(
                "Forcing the stretch" to "Only go as low as feels comfortable.",
                "Tense shoulders" to "Let your shoulders melt away from your ears.",
                "Holding the breath" to "Breathe into your back."
            ),
            stretchBreathing
        ),
        "downward_dog" to guide(
            listOf(
                "Start on hands and knees.",
                "Tuck your toes and lift your hips up and back.",
                "Straighten your legs and press your heels towards the floor.",
                "Keep your arms straight and head between your arms."
            ),
            listOf("Hamstrings", "Calves", "Shoulders", "Back"),
            listOf(
                "Rounded back" to "Bend your knees slightly to lengthen your spine.",
                "Weight in wrists" to "Press through your whole palm and fingers.",
                "Shrugged shoulders" to "Draw your shoulders away from your ears."
            ),
            stretchBreathing
        ),
        "hip_stretches" to guide(
            listOf(
                "Kneel on one knee with the other foot in front.",
                "Shift your hips forward until you feel a stretch.",
                "Keep your torso upright.",
                "Hold, then switch sides."
            ),
            listOf("Hip flexors", "Glutes", "Quadriceps"),
            listOf(
                "Arching the back" to "Tuck your pelvis slightly.",
                "Bouncing" to "Hold the stretch still.",
                "Knee pain" to "Use a cushion under your back knee."
            ),
            stretchBreathing
        ),
        "gentle_stretches" to guide(
            listOf(
                "Stand tall and roll your shoulders slowly.",
                "Reach your arms overhead and lean side to side.",
                "Gently stretch your neck, arms and legs.",
                "Hold each stretch for a few breaths."
            ),
            listOf("Full body"),
            listOf(
                "Stretching cold muscles hard" to "Keep it gentle and gradual.",
                "Bouncing" to "Hold each stretch steady.",
                "Holding the breath" to "Breathe slowly throughout."
            ),
            stretchBreathing
        ),
        "mobility_drills" to guide(
            listOf(
                "Make slow arm circles forwards and backwards.",
                "Do hip circles with hands on your hips.",
                "Swing each leg forward and back with control.",
                "Finish with gentle torso twists."
            ),
            listOf("Shoulders", "Hips", "Spine"),
            listOf(
                "Moving too fast" to "Use slow, controlled movements.",
                "Small range" to "Gradually increase your range of motion.",
                "Forcing joints" to "Stay within a pain-free range."
            ),
            stretchBreathing
        ),
        "breathing" to guide(
            listOf(
                "Sit or lie down comfortably.",
                "Place one hand on your chest and one on your belly.",
                "Breathe in through your nose for four counts, filling your belly.",
                "Breathe out slowly through your mouth for six counts."
            ),
            listOf("Diaphragm", "Core"),
            listOf(
                "Chest breathing" to "Let your belly rise, not your shoulders.",
                "Rushing" to "Make each exhale longer than the inhale.",
                "Tension" to "Relax your jaw and shoulders."
            ),
            listOf(
                "Inhale for four counts.",
                "Hold gently for one count.",
                "Exhale for six counts."
            )
        )
    )

    fun guideFor(exercise: Exercise): ExerciseGuide = guides[exercise.id] ?: guide(
        listOf("Move with control through the full range of motion."),
        exercise.focusAreas.map { it.label },
        emptyList(),
        cardioBreathing
    )
}
