# RepWeave website

Marketing site, legal pages, support and articles for the RepWeave: Fitness & Workout app (Android and iOS). The
apps read the same articles from a JSON feed.

- **Stack:** Next.js 16 (App Router) with `output: "export"`, React 19, Tailwind CSS 4, TypeScript.
- **Hosting:** Firebase Hosting serves the static `out/` folder. There is no server code.
- **Pages:** Home, Features, Articles (index and one page per article), Support & FAQ, Privacy Policy, Terms of Service, Delete your data, and a 404 page.
- **SEO:** per-page titles, descriptions and canonical links, Open Graph and Twitter images, `sitemap.xml`, `robots.txt`, a web manifest, and JSON-LD (Organization, MobileApplication, FAQPage, Article, BreadcrumbList).
- **Speed:** every page is pre-rendered HTML; screenshots are pre-sized WebP with `srcset`; images below the fold load lazily; the font is self-hosted; the mobile menu and FAQ accordions work without JavaScript.

## Commands

Node.js 20 or later.

```bash
npm install
npm run dev          # http://localhost:3000, with live reload
npm run build        # generates images, builds the site into out/
npm start            # serves out/ like Firebase does, on http://localhost:4173
npm run lint
npm run screenshots  # re-process app screenshots (see below)
npm run images       # regenerate article covers and social images only
```

## Before you publish: values to confirm

Apple and Google review the Privacy Policy, Terms and Support pages, so these must be right.

1. **`src/lib/site.ts`:** the company details are filled in (AIM Digital Technologies Pvt Ltd, its Islamabad address, reachus@aimdigital.tech, Pakistan law). Check the values still marked `CONFIRM`:
   - The site address is set automatically: the Firebase project's `https://<project-id>.web.app` for now (see "Deploying" below), or a custom domain later through `NEXT_PUBLIC_SITE_URL`.
   - `deletionDays` and `logRetentionDays`: the retention commitments in the Privacy Policy.
   - `appIdLocation`: where users find their app ID. Android shows it at Settings › App ID; the iOS app must match.
   - `appStoreUrl` and `playStoreUrl`: fill these in when the listings go live. Until then the buttons say "Coming soon".
2. **Statements in `content/legal/privacy.md` to check with the backend team:**
   - Our AI service providers keep data confidential and use it only to provide their service to us. Name or check the provider and its terms.
   - The food scanner keeps a thumbnail of each scanned photo in the scan log.
   - There are no analytics or crash-reporting SDKs. If you add Firebase Analytics, Crashlytics or similar to either app, update the policy and the store privacy forms first.
3. **Statements in `content/legal/terms.md`:**
   - "The App is currently free". Change section 8 if you launch with paid features.
   - The liability cap of USD 50 in section 13. Have it reviewed by a lawyer.
4. **iOS:** the Support and Privacy pages describe iPhone permissions (Motion & Fitness, Camera, Notifications, Microphone and Speech Recognition). Check them against the finished iOS app.
5. **Store badges:** download the official badges from Apple and Google and save them as `public/badges/app-store.svg` and `public/badges/google-play.svg`. The site uses them automatically when the files are present.

The legal texts are Markdown with `{{placeholders}}` filled in from `site.ts`, so you can edit the wording freely. Change `legalUpdated` in `site.ts` whenever you change them.

## App changes needed

- **App ID on iOS.** The app has no accounts, so deleting server data needs the random app ID (`ClientIdStore`). Android shows it at Settings › App ID with tap-to-copy; build the same row in the iOS app.
- **Link the policy from the app.** Set `PrivacyPolicyUrl` in `SettingsScreen.kt` to `https://<your domain>/privacy`. The stores also ask for the privacy policy URL, the support URL (`/support`) and, for Google Play, a data deletion URL (`/delete-data`).

## Articles

Articles are Markdown files in `content/articles/`. The file name is the URL slug.

```markdown
---
title: "How Many Steps a Day Do You Really Need?"
description: One or two sentences, shown in cards, search results and the app.
category: Activity
theme: steps            # steps | strength | sleep | nutrition | mindset (picks the cover art)
tags: [walking, steps]
publishedAt: 2026-12-08
updatedAt: 2026-12-10   # optional
author: RepWeave Team # optional
coverAlt: Footsteps on a blue gradient
---

Write the article in Markdown. Use ## and ### headings, lists, > quotes, tables and links.
```

`npm run build` creates the cover (`public/images/articles/<slug>.webp`) and the social image (`public/og/articles/<slug>.jpg`) for every new article automatically.

### Article feed for the apps

The build writes static JSON files that the apps can fetch:

| URL | Contents |
| --- | --- |
| `/api/v1/articles.json` | `{ version, generatedAt, site, articles: [...] }`: every article's summary, newest first |
| `/api/v1/articles/<slug>.json` | One article: the summary fields plus `disclaimer`, `headings`, `blocks`, `markdown` and `html` |

Summary fields: `slug`, `title`, `description`, `category`, `theme`, `tags`, `author`, `publishedAt`, `updatedAt`, `readingMinutes`, `cover { url, alt, width, height }`, `webUrl`, `detailUrl`.

To render natively (for example in Jetpack Compose or SwiftUI), use `blocks`, an ordered list of:

```jsonc
{ "type": "heading", "level": 2, "id": "what-the-research-says", "text": "What the research says" }
{ "type": "paragraph", "text": "Plain text", "markdown": "Text with **bold** and [links](https://...)" }
{ "type": "list", "ordered": false, "items": [{ "text": "...", "markdown": "..." }] }
{ "type": "quote", "text": "...", "markdown": "..." }
{ "type": "table", "header": ["Exercise", "Work time"], "rows": [["Push-ups", "30 seconds"]] }
```

Or show `html` in a web view. Links in it are absolute. Responses are cached for 5 minutes and allow cross-origin requests. Version 1 is a contract: add fields freely, but do not rename or remove any without moving to `/api/v2`.

## Screenshots

`screenshots-src/*.png` are raw 1080 x 2160 screenshots from the Android app. `npm run screenshots` repaints a clean status bar (9:41, full battery, no notification icons) and writes `public/screenshots/<name>-360.webp` and `-720.webp`. To add a screen, drop the PNG in `screenshots-src/`, run the script, and add an entry to `src/lib/screens.ts`.

## Deploying to Firebase Hosting

```bash
npm install -g firebase-tools
firebase login
firebase use --add                 # pick the Firebase project; this creates .firebaserc
firebase deploy --only hosting     # builds the site first, then uploads out/
```

`firebase deploy` runs `npm run build` itself (the `predeploy` hook in `firebase.json`), and the build uses the project's default address, `https://<project-id>.web.app`, for canonical links, the sitemap, social images and the article feed. Until a project is selected, builds use the local preview address and print a warning: fine for `npm start`, never for a deploy.

To preview before going live: `firebase hosting:channel:deploy preview`.

**Custom domain later:** add it under Hosting in the Firebase console, then deploy with the domain set, so links and the feed use it:

```bash
# PowerShell
$env:NEXT_PUBLIC_SITE_URL = "https://repweave.aimdigital.tech"; firebase deploy --only hosting
```

To make it permanent, change the `url` line in `src/lib/site.ts` to the domain. (A `.env.production` file also works, but git ignores it, so it would have to be created on every computer that deploys.)

`firebase.json` sets clean URLs (`/privacy` serves `privacy.html`), security headers, long-term caching for hashed assets and images, and CORS for the feed.

### Note for Windows

On Windows, `next build` writes the router's prefetch files to the wrong paths (a Next.js bug: it joins paths with `\`). `npm run build` runs `scripts/fix-export-segments.mjs` afterwards to move them; it does nothing on macOS and Linux. Always build with `npm run build`, not `npx next build`.

## Project layout

```text
content/articles/   Markdown articles
content/legal/      Privacy Policy and Terms (Markdown with placeholders)
public/             Screenshots, article images, social images, logo
screenshots-src/    Raw app screenshots
scripts/            Image generation, screenshot processing, local server, Windows fix
src/app/            Pages, the article feed, sitemap, robots and manifest
src/components/     Header, footer, phone frame, store buttons, FAQ, icons
src/lib/            Site settings, features, FAQ, articles, legal and feed helpers
```
