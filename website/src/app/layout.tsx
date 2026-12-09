import type { Metadata, Viewport } from "next";
import { Plus_Jakarta_Sans } from "next/font/google";
import { SiteFooter } from "@/components/SiteFooter";
import { SiteHeader } from "@/components/SiteHeader";
import { JsonLd } from "@/components/JsonLd";
import { absoluteUrl, site } from "@/lib/site";
import "./globals.css";

// One variable font file, self-hosted by Next at build time (no request to Google at runtime).
const jakarta = Plus_Jakarta_Sans({
  variable: "--font-jakarta",
  subsets: ["latin"],
  display: "swap",
});

export const metadata: Metadata = {
  metadataBase: new URL(site.url),
  title: {
    default: `${site.name}: AI Workout Planner, Coach & Health Tracker`,
    template: `%s · ${site.name}`,
  },
  description: site.description,
  applicationName: site.name,
  keywords: [
    "AI fitness app",
    "AI personal trainer",
    "workout planner",
    "home workouts",
    "step counter",
    "weight tracker",
    "meal planner",
    "calorie counter",
    "food scanner",
    "sleep tracker",
    "AI coach",
  ],
  authors: [{ name: site.company }],
  creator: site.company,
  publisher: site.company,
  category: "health",
  alternates: { canonical: "/" },
  openGraph: {
    type: "website",
    siteName: site.name,
    locale: "en_US",
    url: "/",
    title: `${site.name}: your AI personal trainer`,
    description: site.description,
    images: [{ url: "/og.jpg", width: 1200, height: 630, alt: `${site.name} app screens` }],
  },
  twitter: {
    card: "summary_large_image",
    title: `${site.name}: your AI personal trainer`,
    description: site.description,
    images: ["/og.jpg"],
  },
  robots: { index: true, follow: true },
  formatDetection: { telephone: false },
};

export const viewport: Viewport = {
  themeColor: "#4c5dff",
  colorScheme: "light",
};

const organizationJsonLd = {
  "@context": "https://schema.org",
  "@type": "Organization",
  name: site.company,
  alternateName: site.companyBrand,
  url: site.companyUrl,
  email: site.supportEmail,
  address: { "@type": "PostalAddress", streetAddress: site.companyAddress },
  sameAs: site.companyProfiles,
  brand: { "@type": "Brand", name: site.name, logo: absoluteUrl("/logo.png"), url: site.url },
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="en" className={`${jakarta.variable} h-full`}>
      <body className="flex min-h-full flex-col">
        <a
          href="#main"
          className="sr-only z-[60] rounded-full bg-brand-500 px-5 py-3 font-semibold text-white focus:not-sr-only focus:fixed focus:top-3 focus:left-3"
        >
          Skip to content
        </a>
        <SiteHeader />
        <main id="main" className="flex-1">
          {children}
        </main>
        <SiteFooter />
        <JsonLd data={organizationJsonLd} />
      </body>
    </html>
  );
}
