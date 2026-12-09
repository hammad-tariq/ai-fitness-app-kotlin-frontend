import type { ComponentType, SVGProps } from "react";
import {
  CameraIcon,
  ChatIcon,
  DumbbellIcon,
  FootprintsIcon,
  MoonIcon,
  ScaleIcon,
  SparklesIcon,
  TrendIcon,
  UtensilsIcon,
} from "@/components/icons";
import type { ScreenKey } from "./screens";

type Icon = ComponentType<SVGProps<SVGSVGElement>>;

export type Feature = {
  id: string;
  /** Short name for cards and the features page menu. */
  name: string;
  title: string;
  summary: string;
  points: string[];
  icon: Icon;
  /** Tailwind classes for the icon tile. */
  tint: string;
  screen?: ScreenKey;
};

/**
 * What the app does, written from what the Android app actually ships. Keep it in step
 * with the apps: store reviewers compare the site with the app.
 */
export const features: Feature[] = [
  {
    id: "plan",
    name: "Personal plan",
    title: "A training plan built around you",
    summary:
      "Answer a few quick questions about your goal, body, experience, diet and schedule. AI Fitness turns your answers into a weekly plan that fits the days you can train.",
    points: [
      "Lose weight, build muscle or gain endurance: you choose the goal",
      "Right for you whether you are new to training or experienced",
      "Tell it about injuries or limitations, and the plan steers around them",
      "Sessions spread across the days you commit to",
    ],
    icon: SparklesIcon,
    tint: "bg-brand-50 text-brand-600",
    screen: "plan",
  },
  {
    id: "workouts",
    name: "Guided workouts",
    title: "Guided workouts, with a video for every move",
    summary:
      "Pick a workout from the library or follow your plan. The guided player shows how to do each exercise, counts down every set and runs your rest timer, so all you do is move.",
    points: [
      "Workouts by focus area, plus warm-ups and picks for you",
      "Video demonstrations for each exercise",
      "A voice countdown and a cue for the next move",
      "Choose your rest time, countdown and voice counting",
      "Build and save your own workouts",
    ],
    icon: DumbbellIcon,
    tint: "bg-lavender/25 text-[#5b3fd1]",
    screen: "player",
  },
  {
    id: "coach",
    name: "AI Coach",
    title: "An AI coach you can actually talk to",
    summary:
      "Ask about training, food, recovery or motivation and get a clear answer in seconds. Type or speak your question, and have the reply read aloud while you train.",
    points: [
      "Ready-made questions to get you started",
      "Voice input and read-aloud replies",
      "Your past conversations, saved and easy to reopen",
      "Share a useful answer with a friend",
    ],
    icon: ChatIcon,
    tint: "bg-sky/15 text-[#1d7fb0]",
    screen: "coach",
  },
  {
    id: "steps",
    name: "Step counter",
    title: "A step counter that barely touches your battery",
    summary:
      "AI Fitness counts your steps with your phone's built-in motion sensor, all day, without a wearable. Watch the ring fill toward your daily goal.",
    points: [
      "Set your own daily step goal",
      "Estimated calories, distance and active minutes",
      "Resets automatically at midnight",
      "Daily and weekly history in Progress",
    ],
    icon: FootprintsIcon,
    tint: "bg-action/10 text-action",
    screen: "steps",
  },
  {
    id: "weight",
    name: "Weight tracker",
    title: "See where your weight is really heading",
    summary:
      "Log your weight in seconds and see the trend toward your target, instead of worrying about the number on any one day.",
    points: [
      "Current and target weight at a glance",
      "Easy weigh-in logging",
      "A clear trend chart and your recent entries",
    ],
    icon: ScaleIcon,
    tint: "bg-coral/20 text-[#d2484b]",
    screen: "weight",
  },
  {
    id: "nutrition",
    name: "Nutrition & meals",
    title: "Eat for your goal, one simple meal at a time",
    summary:
      "Keep an eye on calories, protein, carbs and fat, plan your meals for the days ahead, and drink enough water with gentle reminders.",
    points: [
      "Daily calories and macros",
      "Meal planner for breakfast, lunch, snacks and dinner",
      "Browse recipes or add your own meals",
      "Water tracker with reminders you control",
    ],
    icon: UtensilsIcon,
    tint: "bg-mint/25 text-[#14895c]",
    screen: "nutrition",
  },
  {
    id: "scan",
    name: "Food scanner",
    title: "Snap your plate, see the calories",
    summary:
      "Not sure what is in your meal? Take a photo and AI Fitness estimates the calories and macros, then adds the meal to your day.",
    points: [
      "Calories, protein, carbs, fat and fiber from one photo",
      "Add a scanned meal straight to your meal plan",
      "A log of everything you have scanned",
    ],
    icon: CameraIcon,
    tint: "bg-lime/35 text-[#4d7a0b]",
  },
  {
    id: "sleep",
    name: "Sleep & alarm",
    title: "Better sleep, with a tracker and a wake-up alarm",
    summary:
      "Track your sleep with one tap at bedtime, or add a night by hand. Rate how you slept, set a regular bedtime and wake up to the sound you choose.",
    points: [
      "One-tap sleep tracking or manual entry",
      "Rate each night and spot what helps",
      "Bedtime and alarm, with repeat days and snooze",
      "Weekly and monthly sleep history",
    ],
    icon: MoonIcon,
    tint: "bg-[#1d1b4b]/10 text-[#3b36a8]",
    screen: "sleep",
  },
  {
    id: "progress",
    name: "Progress",
    title: "All your progress on one screen",
    summary:
      "Workouts done, calories burned, steps, nutrition, weight and sleep come together in Progress, so you can see your week and keep your streak going.",
    points: [
      "Workouts and calories burned this week",
      "Your weekly plan, session by session",
      "Steps, nutrition, weight change and sleep average",
    ],
    icon: TrendIcon,
    tint: "bg-brand-50 text-brand-600",
    
  },
];

export function getFeature(id: string): Feature {
  const feature = features.find((f) => f.id === id);
  if (!feature) throw new Error(`Unknown feature ${id}`);
  return feature;
}
