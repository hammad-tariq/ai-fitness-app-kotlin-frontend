/**
 * Everything about the app and the company that pages, legal texts and metadata use.
 *
 * Before publishing, check every value marked "CONFIRM": they appear in the Privacy Policy,
 * Terms of Service and Support pages that Apple and Google review.
 */
export const site = {
  name: "AI Fitness",
  tagline: "Your AI personal trainer, in your pocket",
  description:
    "AI Fitness builds a workout plan around your goal, then helps you follow it: guided workouts, a step counter, weight tracking, meal planning, an AI food scanner, a sleep tracker with a smart alarm, and an AI coach you can chat with. For Android and iPhone.",
  /**
   * CONFIRM: the public address of the site, without a trailing slash. Used for canonical
   * links, the sitemap and the article feed. Set NEXT_PUBLIC_SITE_URL when building for
   * another domain (for example the Firebase default, https://<project-id>.web.app).
   */
  url: (process.env.NEXT_PUBLIC_SITE_URL ?? "https://aifitness.aimtech.tech").replace(/\/$/, ""),

  /** CONFIRM: the legal name of the company that publishes the app. */
  company: "AimTech",
  /** CONFIRM: the company's postal address (shown in the legal pages when filled in). */
  companyAddress: "",
  /** CONFIRM: these mailboxes must exist before the apps are submitted. */
  supportEmail: "support@aimtech.tech",
  privacyEmail: "privacy@aimtech.tech",
  /** CONFIRM: the country or state whose law governs the Terms of Service. */
  governingLaw: "",

  /** Date the current legal texts take effect. Update it whenever they change. */
  legalUpdated: "2026-12-08",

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
