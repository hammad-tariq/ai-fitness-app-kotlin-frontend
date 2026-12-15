# RepWeave: Fitness & Workout for iPhone

The iOS version of the RepWeave app, written in SwiftUI. It talks to the same backend as the
Android app (`backend/`) and follows the Android app's screens and rules.

- iOS 17 or newer, iPhone only
- SwiftUI with Observation (`@Observable`), no third-party packages
- Bundle ID `fitnessapp.workout.yoga.gym.wellness.aifitnessapp.repweave.trainer` (the same as the Android application ID)

> **Not compiled yet.** This code was written on Windows, where there is no Swift compiler.
> Expect a few build errors on the first build in Xcode. Send them over and they will be fixed.

## What's in version 1

| Area | Screens |
| --- | --- |
| Start | Splash, intro, the assessment (goal, gender, age, weight, experience, limitations, diet, days per week, sleep) |
| Home | Plan card for this week, workout series, Scan Your Food |
| Workout | Focus areas, Pick for You, warm-ups, programs, your own workouts (create, rename, edit, delete), exercise instructions with the muscle map, the workout player (timer, rest, countdown, beeps and spoken counting, demo videos), workout settings |
| Nutrition | Today's calories and macros against targets from the assessment, food scan (camera or photo library, analysis, Add to log), scan history with delete |
| AI Coach | Suggestions, chat with regenerate, like/dislike, copy, read aloud and voice input, Recent Chat (open, share, delete), share a chat |
| Settings | Workout settings, background music volume, language, rate, feedback, share, privacy policy, **App ID** (tap to copy) |

**Not in version 1** (the Android app has them; they come later): steps, sleep, weight and
water tracking, the meal planner, the Progress tab, and other days on the Nutrition tab. The
nutrition targets use the assessment weight, because weight logging isn't there yet.

## Open and run

1. On a Mac with Xcode 16 or newer, open `ios/AIFitness.xcodeproj`.
2. Copy `ios/Config/Secrets.example.plist` to `ios/AIFitness/Secrets.plist` and fill in
   `FITNESS_API_KEY` (the same value as in the Android app's `local.properties`).
   `Secrets.plist` is git-ignored; never commit it.
3. In the **AIFitness** target › Signing & Capabilities, pick your team.
4. Pick an iPhone simulator or your iPhone and press Run.

The camera needs a real iPhone. In the simulator, use the gallery button on the scan screen.

Unit tests for the ported logic (nutrition targets, the coach's profile note, meal types) are in
`AIFitnessTests`: Product › Test.

## Before the App Store

- **App icon:** add a 1024 × 1024 PNG (no transparency) to `Assets.xcassets/AppIcon`.
- **Links:** fill in `AppLinks` in `Features/Settings/SettingsView.swift`: the App Store URL
  (used by Share and Rate Us) and the privacy policy URL on the website. Until then those rows
  show a message instead of opening a wrong address.
- **Large images:** some photos in `Assets.xcassets/Images` are very large (the statues are
  3900 × 2912). The app decodes them at screen size (`Core/AssetImage.swift`), but smaller files
  would make the app download smaller.
- **Privacy labels:** the app sends food photos, coach messages and a random app ID to the
  backend. The App ID row in Settings is what users quote when they ask for their data to be
  deleted (see the website's delete-data page).

## Layout

```
AIFitness/
  App/          app entry, AppModel (profile, plan, app ID), tabs and navigation routes
  Core/         theme, shared views, images, dates, share sheet
  Data/         API client, JSON helpers, food scan and coach API
  Features/
    Onboarding/ Assessment/ Home/ Workouts/ Nutrition/ Coach/ Settings/
Config/         Info.plist, Secrets.example.plist
AIFitnessTests/ unit tests
```

Navigation is one `NavigationStack` in `App/MainTabView.swift`: pages are `AppRoute` values,
pushed over the tab bar. Shared state is passed with `.environment`: `AppModel`, `Router` and
`WorkoutFlow`. The coach chat lives in `CoachSession.shared`, so it survives tab switches.

## Permissions

`Config/Info.plist` explains each one to the user:

- Camera: food scan photos
- Microphone and speech recognition: speaking a message to the AI Coach

Photos are picked with the system picker, which needs no permission.
