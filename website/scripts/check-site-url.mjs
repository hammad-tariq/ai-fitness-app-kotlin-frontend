// Warns when a build still uses the local preview address, so it is not deployed by mistake.
// The address comes from src/lib/site.ts: NEXT_PUBLIC_SITE_URL, else the Firebase project.
import fs from "node:fs";
import path from "node:path";

const sitemap = path.resolve(import.meta.dirname, "..", "out", "sitemap.xml");
const loc = fs.existsSync(sitemap) ? fs.readFileSync(sitemap, "utf8").match(/<loc>([^<]+)<\/loc>/)?.[1] : undefined;

if (loc && /\/\/(localhost|127\.0\.0\.1)/.test(loc)) {
  console.warn(
    [
      "",
      "  !  This build uses the local preview address (" + new URL(loc).origin + ") in its links.",
      "     Fine for `npm start`, but do not deploy it. Run `firebase use --add` to pick the",
      "     Firebase project (or set NEXT_PUBLIC_SITE_URL), then build again.",
      "     `firebase deploy` rebuilds with the right address automatically.",
      "",
    ].join("\n"),
  );
} else if (loc) {
  console.log(`check-site-url: links use ${new URL(loc).origin}`);
}
