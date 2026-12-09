import fs from "node:fs";
import path from "node:path";
import { site } from "@/lib/site";
import { PhoneIcon } from "./icons";

/**
 * "App Store" and "Google Play" buttons.
 *
 * Apple and Google ask that their official badge artwork be used. Download it from
 * https://developer.apple.com/app-store/marketing/guidelines/ and
 * https://play.google.com/intl/en_us/badges/ and save it as public/badges/app-store.svg and
 * public/badges/google-play.svg (or .png): the site then shows those files instead of the
 * placeholder buttons below. The check runs at build time.
 */
function officialBadge(name: "app-store" | "google-play"): string | null {
  for (const ext of ["svg", "png"]) {
    if (fs.existsSync(path.join(process.cwd(), "public", "badges", `${name}.${ext}`))) {
      return `/badges/${name}.${ext}`;
    }
  }
  return null;
}

function GooglePlayGlyph() {
  return (
    <svg viewBox="0 0 24 26" width="22" height="24" aria-hidden="true">
      <path d="M1.2.6 13.4 13 1.2 25.4C.8 25.1.6 24.6.6 24V2c0-.6.2-1.1.6-1.4z" fill="#00d7fe" />
      <path d="M17.5 8.9 13.4 13l4.1 4.1 4.9-2.8c1.4-.8 1.4-2.1 0-2.9z" fill="#ffce00" />
      <path d="M13.4 13 1.2 25.4c.5.5 1.3.5 2.2 0l14.1-8.3z" fill="#ff3a44" />
      <path d="M13.4 13 17.5 8.9 3.4.6C2.5.1 1.7.1 1.2.6z" fill="#00f076" />
    </svg>
  );
}

type Store = {
  key: "app-store" | "google-play";
  url: string;
  small: string;
  big: string;
  platform: string;
  glyph: React.ReactNode;
};

const stores: Store[] = [
  {
    key: "app-store",
    url: site.appStoreUrl,
    small: "Download on the",
    big: "App Store",
    platform: "iPhone",
    glyph: <PhoneIcon width={22} height={22} />,
  },
  {
    key: "google-play",
    url: site.playStoreUrl,
    small: "GET IT ON",
    big: "Google Play",
    platform: "Android",
    glyph: <GooglePlayGlyph />,
  },
];

export function StoreButtons({ tone = "dark", className = "" }: { tone?: "dark" | "light"; className?: string }) {
  return (
    <div className={`flex flex-wrap items-center gap-3 ${className}`}>
      {stores.map((store) => {
        const badge = officialBadge(store.key);
        const live = Boolean(store.url);
        const label = live ? `${store.small} ${store.big}` : `${store.big}: coming soon`;
        const body = badge ? (
          // eslint-disable-next-line @next/next/no-img-element -- official badge artwork
          <img src={badge} alt={label} height={52} className="h-[52px] w-auto" />
        ) : (
          <span
            className={`inline-flex h-[52px] min-w-[172px] items-center gap-3 rounded-xl px-4 ring-1 transition ${
              tone === "dark"
                ? "bg-black text-white ring-white/25 hover:ring-white/50"
                : "bg-ink text-white ring-ink hover:bg-black"
            }`}
          >
            {store.glyph}
            <span className="flex flex-col leading-none">
              <span className="text-[0.62rem] font-medium tracking-wide opacity-80">{live ? store.small : "COMING SOON TO"}</span>
              <span className="mt-1 text-[1.15rem] font-semibold tracking-tight">{store.big}</span>
            </span>
          </span>
        );
        return live ? (
          <a key={store.key} href={store.url} aria-label={label} rel="noopener" className="rounded-xl">
            {body}
          </a>
        ) : (
          <span key={store.key} aria-label={label} title={`Coming soon for ${store.platform}`} className="cursor-default">
            {body}
          </span>
        );
      })}
    </div>
  );
}
