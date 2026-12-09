/**
 * Real screenshots of the app, captured on an Android phone (1080 x 2160) and processed by
 * scripts/process-screenshots.mjs into public/screenshots/<key>-360.webp and -720.webp.
 */
export const screens = {
  home: { label: "Home", alt: "AI Fitness home: today's plan workout, 7,842 steps, weight trend, activity and sleep cards" },
  workouts: { label: "Workouts", alt: "Workout library with focus areas, picks for you and warm-up routines" },
  program: { label: "Program", alt: "Full Body Workout with its exercise list and workout settings" },
  player: { label: "Guided player", alt: "Guided workout player counting down a set of push-ups" },
  coach: { label: "AI Coach", alt: "AI Coach chat with suggested workout plans and a message box with voice input" },
  steps: { label: "Steps", alt: "Daily step goal ring at 10,000 steps with estimated calories and distance" },
  weight: { label: "Weight", alt: "Weight progress with current and target weight, a trend chart and recent weigh-ins" },
  assessment: { label: "Assessment", alt: "Assessment question asking for your fitness goal" },
  plan: { label: "Your plan", alt: "AI Fitness creating a personal training plan from the assessment" },
  nutrition: { label: "Nutrition", alt: "Daily nutrition with calories, protein, carbs and fats, food scan and meal planner" },
  sleep: { label: "Sleep", alt: "Sleep tracker with track sleep, manual entry, bedtime and alarm settings" },
} as const;

export type ScreenKey = keyof typeof screens;

export function screenSrc(key: ScreenKey, width: 360 | 720 = 720): string {
  return `/screenshots/${key}-${width}.webp`;
}
