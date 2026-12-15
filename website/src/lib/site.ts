import fs from "node:fs";
import path from "node:path";

/** Used when no address is known yet: fine for local previews, never for a deploy. */
export const PREVIEW_URL = "http://localhost:4180";

/**
 * The Firebase project's default address, https://<project-id>.web.app. The project comes
 * from `firebase deploy` (which sets GCLOUD_PROJECT for its predeploy build) or from the
 * .firebaserc file that `firebase use --add` creates.
 */
function firebaseDefaultUrl(): string | undefined {
  let projectId = process.env.GCLOUD_PROJECT;
  if (!projectId) {
    try {
      const rc = JSON.parse(fs.readFileSync(path.join(process.cwd(), ".firebaserc"), "utf8"));
      if (typeof rc?.projects?.default === "string") projectId = rc.projects.default;
    } catch {
      // No Firebase project selected yet.
    }
  }
  return projectId ? `https://${projectId}.web.app` : undefined;
}

/**
 * Everything about the app and the company that pages, legal texts and metadata use.
 *
 * Before publishing, check every value marked "CONFIRM": they appear in the Privacy Policy,
 * Terms of Service and Support pages that Apple and Google review.
 */
export const site = {
  /** The brand, used in sentences and page titles. */
  name: "RepWeave",
  /** The app's full name, as shown on the phone and in the stores. */
  appName: "RepWeave: Fitness & Workout",
  tagline: "Your AI personal trainer, in your pocket",
  description:
    "RepWeave builds a workout plan around your goal, then helps you follow it: guided workouts, a step counter, weight tracking, meal planning, an AI food scanner, a sleep tracker with a wake-up alarm, and an AI coach you can chat with. For Android and iPhone.",
  /**
   * The public address of the site, used for canonical links, the sitemap, social images and
   * the article feed. In order of preference:
   * 1. NEXT_PUBLIC_SITE_URL, for a custom domain (for example https://repweave.aimdigital.tech);
   * 2. the Firebase project's default address, https://<project-id>.web.app;
   * 3. the local preview address, until Firebase is connected.
   */
  url: (process.env.NEXT_PUBLIC_SITE_URL || firebaseDefaultUrl() || PREVIEW_URL).replace(/\/$/, ""),

  /** The legal name of the company that publishes the app (copyright, legal pages). */
  company: "AIM Digital Technologies Pvt Ltd",
  /** The company's trading name, for "Powered by". */
  companyBrand: "AIM Digital Technologies",
  companyUrl: "https://aimdigital.tech",
  /** The company's postal address, as published on aimdigital.tech. */
  companyAddress: "Kazani Heights, Islamabad Expressway, Soan Gardens Block H Extension, Islamabad 44000, Pakistan",
  /** Company profiles, listed in the structured data search engines read. */
  companyProfiles: [
    "https://www.linkedin.com/company/aim-digital-technologies/",
    "https://www.facebook.com/aimdigitaltech",
    "https://www.instagram.com/aimdigitaltech/",
  ],
  /** One mailbox handles support, privacy and legal requests. */
  supportEmail: "reachus@aimdigital.tech",
  privacyEmail: "reachus@aimdigital.tech",
  /** The country whose law governs the Terms of Service (where the company is registered). */
  governingLaw: "Pakistan",

  /** Date the current legal texts take effect. Update it whenever they change. */
  legalUpdated: "2026-12-10",

  /** Store listings. Leave empty until the app is live: the buttons then say "Coming soon". */
  appStoreUrl: "",
  playStoreUrl: "",

  /** Minimum age for using the app, stated in the Terms and the Privacy Policy. */
  minimumAge: 13,
  /** CONFIRM: how many days you take, at most, to delete server data after a request. */
  deletionDays: 30,
  /** CONFIRM: how long server request logs (IP address, time) are kept. */
  logRetentionDays: 90,
  /**
   * Where users find their app ID. The Android app shows it in Settings (tap to copy); the
   * iOS app must show it in the same place.
   */
  appIdLocation: "Settings › App ID",
} as const;

export type NavItem = { href: string; label: string };

export const mainNav: NavItem[] = [
  { href: "/features", label: "Features" },
  { href: "/articles", label: "Articles" },
  { href: "/support", label: "Support" },
];

export const footerNav: { title: string; items: NavItem[] }[] = [
  {
    title: "Product",
    items: [
      { href: "/features", label: "Features" },
      { href: "/articles", label: "Articles" },
      { href: "/#download", label: "Download" },
    ],
  },
  {
    title: "Help",
    items: [
      { href: "/support", label: "Support & FAQ" },
      { href: "/delete-data", label: "Delete your data" },
      { href: `mailto:${site.supportEmail}`, label: "Contact us" },
    ],
  },
  {
    title: "Legal",
    items: [
      { href: "/privacy", label: "Privacy Policy" },
      { href: "/terms", label: "Terms of Service" },
    ],
  },
];

export function absoluteUrl(path: string): string {
  return `${site.url}${path.startsWith("/") ? path : `/${path}`}`;
}

/** "December 8, 2026" for an ISO date. */
export function formatDate(iso: string): string {
  return new Date(`${iso}T00:00:00Z`).toLocaleDateString("en-US", {
    year: "numeric",
    month: "long",
    day: "numeric",
    timeZone: "UTC",
  });
}
