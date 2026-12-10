import { marked } from "marked";
import { site } from "./site";

export type Faq = {
  id: string;
  question: string;
  /** Paragraphs; inline Markdown (bold, links) is allowed. */
  answer: string[];
};

export type FaqGroup = { id: string; title: string; items: Faq[] };

const privacy = `[Privacy Policy](/privacy)`;

export const faqGroups: FaqGroup[] = [
  {
    id: "getting-started",
    title: "Getting started",
    items: [
      {
        id: "what-is",
        question: `What is ${site.name}?`,
        answer: [
          `${site.name} is a fitness app for Android and iPhone. It builds a workout plan from a short assessment, guides you through each workout with video and a timer, and brings steps, weight, nutrition, food scanning, sleep and an AI coach together in one place.`,
        ],
      },
      {
        id: "devices",
        question: "Which phones does it work on?",
        answer: [
          `${site.name} is made for **Android phones running Android 7.0 or later** and for **iPhone**. You do not need a smartwatch or fitness band: steps are counted with your phone's built-in motion sensor.`,
        ],
      },
      {
        id: "account",
        question: "Do I need to create an account?",
        answer: [
          `No. There is no sign-up and we never ask for your name, email address or password. When you first open the app it creates a random app ID, which lets features such as the AI Coach, the food scanner, meal plans and sleep tracking keep your history. Read more in our ${privacy}.`,
        ],
      },
      {
        id: "gym",
        question: "Do I need a gym or equipment?",
        answer: [
          "Not for most workouts. Push-ups, squats, lunges, planks, core work and stretches use only your body weight, so a little floor space is enough. Some strength workouts, such as Upper Body, use dumbbells, and Step-ups need a sturdy step or bench.",
          "If you have trained before, your plan can also include barbell lifts such as the bench press and deadlift. Beginner plans swap these for dumbbell or body-weight exercises.",
        ],
      },
      {
        id: "offline",
        question: "Does the app work offline?",
        answer: [
          "Step counting, weight tracking, your plan and workout history work without a connection. The AI Coach, the food scanner, recipes, meal plans and sleep history need the internet. Exercise videos need a connection the first time they play, and are then kept on your phone.",
        ],
      },
    ],
  },
  {
    id: "workouts",
    title: "Plan and workouts",
    items: [
      {
        id: "plan",
        question: "How is my training plan created?",
        answer: [
          "After you install the app, a short assessment asks about your goal, gender, weight, age, training experience, physical limitations, diet, sleep and how many days a week you can train. Your plan is built from those answers and spread across the days you choose.",
          "If your goal or schedule changes, take the assessment again and you get a new plan.",
        ],
      },
      {
        id: "workout-settings",
        question: "Can I change the rest time or turn off the voice?",
        answer: [
          "Yes. In a workout, open the settings to change the rest time and the countdown, turn voice counting on or off, and set the volume or mute sound.",
        ],
      },
      {
        id: "videos",
        question: "Exercise videos are not playing. What can I do?",
        answer: [
          "Check that you are connected to the internet: each video downloads the first time it plays. If a video stays blank, close the workout and open it again. Videos play muted when another app is playing audio, such as your music.",
        ],
      },
      {
        id: "safety",
        question: "Is the app safe for me if I have a health condition?",
        answer: [
          `${site.name} gives general fitness information, not medical advice. If you have a medical condition, an injury, are pregnant, or have not exercised for a long time, talk to a doctor before starting a new program, and stop any exercise that causes pain, dizziness or shortness of breath.`,
        ],
      },
    ],
  },
  {
    id: "steps",
    title: "Steps and activity",
    items: [
      {
        id: "steps-not-counting",
        question: "My steps are not counting. How do I fix it?",
        answer: [
          `**On Android:** open Settings › Apps › ${site.name} › Permissions and allow **Physical activity**. Allow notifications too, because Android shows a small notification while steps are being counted. If counting stops in the background, open Settings › Apps › ${site.name} › Battery and choose **Unrestricted**.`,
          `**On iPhone:** open Settings › Privacy & Security › Motion & Fitness, turn on **Fitness Tracking**, and make sure ${site.name} is allowed.`,
        ],
      },
      {
        id: "steps-notification",
        question: "Why is there a notification while steps are counted?",
        answer: [
          "Android requires apps that count steps in the background to show a notification. It uses very little battery, because counting happens on the phone's low-power motion chip.",
        ],
      },
      {
        id: "steps-differ",
        question: "Why is my step count different from another app?",
        answer: [
          "Apps count from slightly different sources and at different times, so small differences are normal. Calories, distance and active minutes are estimates based on your steps and body weight.",
        ],
      },
    ],
  },
  {
    id: "nutrition",
    title: "Nutrition and food scanning",
    items: [
      {
        id: "scan-accuracy",
        question: "How accurate is the food scanner?",
        answer: [
          "The scanner estimates the food, calories and macros from your photo. It works best with good light and the whole plate in view. Estimates from photos are approximate, especially for sauces, oils and mixed dishes, so use them as a guide.",
        ],
      },
      {
        id: "water",
        question: "I am not getting water reminders.",
        answer: [
          `Turn on **Water Notification** in the water tracker and allow notifications for ${site.name} in your phone's settings. Reminders stop for the day once you reach your goal.`,
        ],
      },
    ],
  },
  {
    id: "sleep",
    title: "Sleep and alarm",
    items: [
      {
        id: "alarm",
        question: "My wake-up alarm did not ring.",
        answer: [
          `**On Android:** allow **Alarms & reminders** for ${site.name} (Settings › Apps › ${site.name}) so the alarm rings on time, allow notifications, and check that the alarm volume is up.`,
          `**On iPhone:** allow notifications for ${site.name}, and check your Focus settings and the volume.`,
        ],
      },
      {
        id: "sleep-tracking",
        question: "How does sleep tracking work?",
        answer: [
          "Tap **Track Sleep** when you go to bed and stop it when you wake up, or add a night by hand. Rate how you slept to see which habits help. Your nights are shown by week and by month.",
        ],
      },
    ],
  },
  {
    id: "coach",
    title: "AI Coach",
    items: [
      {
        id: "coach-what",
        question: "Is the AI Coach a real person?",
        answer: [
          "No. The coach is an artificial intelligence that answers questions about training, nutrition, recovery and motivation. It can be helpful, but it can also be wrong, and it does not replace a doctor, dietitian or qualified trainer.",
        ],
      },
      {
        id: "coach-voice",
        question: "Voice input or read-aloud is not working.",
        answer: [
          "**Voice input** uses your phone's speech recognition. On Android, make sure a speech service such as Speech Recognition and Synthesis from Google is installed. On iPhone, allow Microphone and Speech Recognition for the app.",
          "**Read aloud** uses your phone's text-to-speech voice. Check that the media volume is up and that a voice is installed for your language.",
        ],
      },
    ],
  },
  {
    id: "privacy",
    title: "Privacy and your data",
    items: [
      {
        id: "data",
        question: "What data does the app collect?",
        answer: [
          `Your profile, steps, weight and workout history stay on your phone. Coach messages, food photos, meal plans and sleep logs are sent to our servers so those features can work, linked to a random app ID rather than your name. There are no ads and we do not sell your data. The ${privacy} explains everything in detail.`,
        ],
      },
      {
        id: "delete",
        question: "How do I delete my data?",
        answer: [
          "Uninstalling the app deletes everything stored on your phone. To delete the data on our servers as well, follow the steps on our [data deletion page](/delete-data).",
        ],
      },
    ],
  },
];

export const allFaqs = faqGroups.flatMap((g) => g.items);

/** The questions shown on the home page. */
export const homeFaqIds = ["account", "devices", "gym", "data"];

export function faqHtml(paragraph: string): string {
  return marked.parseInline(paragraph, { async: false }) as string;
}

/** Plain text for structured data. */
export function faqText(faq: Faq): string {
  return faq.answer
    .map((p) => p.replace(/\*\*(.+?)\*\*/g, "$1").replace(/\[(.+?)\]\((.+?)\)/g, "$1"))
    .join(" ");
}
