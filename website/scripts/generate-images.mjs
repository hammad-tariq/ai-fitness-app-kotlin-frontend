// Generates the site's artwork from code, so no stock images are needed:
//   public/images/articles/<slug>.webp  cover of each article (1200 x 675), also used by the apps
//   public/og/articles/<slug>.jpg       share image of each article (1200 x 630)
//   public/og.jpg                       share image of the site (1200 x 630)
//
// Runs before every build (npm run build), so a new article gets its images automatically.
// Text is drawn with the fonts installed on the machine (Segoe UI on Windows, DejaVu/Liberation
// on Linux), so images built on different machines may differ slightly.
import { mkdir, readdir, readFile } from "node:fs/promises";
import path from "node:path";
import matter from "gray-matter";
import sharp from "sharp";

const root = path.resolve(import.meta.dirname, "..");
const articlesDir = path.join(root, "content", "articles");
const coverDir = path.join(root, "public", "images", "articles");
const ogDir = path.join(root, "public", "og", "articles");
const FONT = "'Segoe UI', 'Plus Jakarta Sans', Inter, 'Helvetica Neue', Arial, 'Liberation Sans', 'DejaVu Sans', sans-serif";

const themes = {
  steps: { from: "#3a45f0", via: "#4c5dff", to: "#22d3ee", glow: "#7ee6ff", icon: "footprints" },
  strength: { from: "#5b3df5", via: "#8b7cf6", to: "#4c5dff", glow: "#c4b5ff", icon: "dumbbell" },
  sleep: { from: "#070a2e", via: "#1c2280", to: "#4c5dff", glow: "#9aa3ff", icon: "moon" },
  nutrition: { from: "#0e9f6e", via: "#34c79a", to: "#b5e853", glow: "#d9f99d", icon: "utensils" },
  mindset: { from: "#f17a8c", via: "#f59494", to: "#b7a4ff", glow: "#ffd1dc", icon: "sparkles" },
};

// Same line icons as the site (24 x 24 viewBox).
const icons = {
  // Two filled footprints (sole and toes), clearer than outlines at this size.
  footprints:
    '<g fill="#fff" stroke="none"><ellipse cx="7.6" cy="15.6" rx="2.9" ry="4.4" transform="rotate(-8 7.6 15.6)"/><circle cx="5.4" cy="9.6" r="0.95"/><circle cx="7.3" cy="9" r="1.05"/><circle cx="9.2" cy="9.4" r="0.9"/><ellipse cx="16.4" cy="10.4" rx="2.9" ry="4.4" transform="rotate(8 16.4 10.4)"/><circle cx="14.8" cy="4.2" r="0.9"/><circle cx="16.7" cy="3.8" r="1.05"/><circle cx="18.6" cy="4.4" r="0.95"/></g>',
  dumbbell: '<path d="M6.5 6.5v11M17.5 6.5v11M3 9.5v5M21 9.5v5M6.5 12h11"/>',
  moon: '<path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9z"/>',
  utensils: '<path d="M3 2v7a2 2 0 0 0 2 2h4a2 2 0 0 0 2-2V2M7 2v20"/><path d="M21 15V2a5 5 0 0 0-5 5v6a2 2 0 0 0 2 2h3zm0 0v7"/>',
  sparkles: '<path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9z"/><path d="M19 3v4M17 5h4M5 17v3M3.5 18.5h3"/>',
};

const escapeXml = (s) =>
  String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&apos;");

function wrap(text, maxChars) {
  const lines = [];
  let line = "";
  for (const word of text.split(/\s+/)) {
    if ((line + " " + word).trim().length > maxChars && line) {
      lines.push(line);
      line = word;
    } else {
      line = (line + " " + word).trim();
    }
  }
  if (line) lines.push(line);
  return lines;
}

/** Abstract artwork: gradient, soft light, a dotted grid and the theme's icon. */
function artSvg(theme, width, height, { iconX = width * 0.5, iconY = height * 0.48, iconSize = 300 } = {}) {
  const t = themes[theme];
  const stars =
    theme === "sleep"
      ? Array.from({ length: 40 }, (_, i) => {
          const x = (i * 197) % width;
          const y = (i * 113) % Math.round(height * 0.9);
          const r = 1 + ((i * 7) % 3);
          return `<circle cx="${x}" cy="${y}" r="${r}" fill="#fff" opacity="${0.25 + ((i * 13) % 50) / 100}"/>`;
        }).join("")
      : "";
  const scale = iconSize / 24;
  return `
  <defs>
    <linearGradient id="bg" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0" stop-color="${t.from}"/><stop offset="0.55" stop-color="${t.via}"/><stop offset="1" stop-color="${t.to}"/>
    </linearGradient>
    <radialGradient id="light" cx="0.5" cy="0.5" r="0.5">
      <stop offset="0" stop-color="${t.glow}" stop-opacity="0.75"/><stop offset="1" stop-color="${t.glow}" stop-opacity="0"/>
    </radialGradient>
    <pattern id="dots" width="28" height="28" patternUnits="userSpaceOnUse">
      <circle cx="2" cy="2" r="1.6" fill="#fff" opacity="0.16"/>
    </pattern>
    <filter id="blur"><feGaussianBlur stdDeviation="40"/></filter>
  </defs>
  <rect width="${width}" height="${height}" fill="url(#bg)"/>
  <rect width="${width}" height="${height}" fill="url(#dots)"/>
  ${stars}
  <circle cx="${width * 0.85}" cy="${height * 0.1}" r="${height * 0.45}" fill="#fff" opacity="0.10"/>
  <circle cx="${width * 0.08}" cy="${height * 0.95}" r="${height * 0.38}" fill="#000" opacity="0.10"/>
  <circle cx="${iconX}" cy="${iconY}" r="${iconSize * 0.95}" fill="url(#light)"/>
  <circle cx="${iconX}" cy="${iconY}" r="${iconSize * 0.62}" fill="#fff" opacity="0.14"/>
  <circle cx="${iconX}" cy="${iconY}" r="${iconSize * 0.62}" fill="none" stroke="#fff" stroke-opacity="0.35" stroke-width="2"/>
  <g transform="translate(${iconX - iconSize / 2} ${iconY - iconSize / 2}) scale(${scale})" fill="none" stroke="#fff" stroke-width="${1.6}" stroke-linecap="round" stroke-linejoin="round">
    ${icons[t.icon]}
  </g>`;
}

async function cover(slug, theme) {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="1200" height="675">${artSvg(theme, 1200, 675, { iconSize: 260 })}</svg>`;
  await sharp(Buffer.from(svg)).webp({ quality: 82, effort: 6 }).toFile(path.join(coverDir, `${slug}.webp`));
}

async function articleOg(slug, theme, title, category, logo) {
  const lines = wrap(title, 24).slice(0, 4);
  const titleSvg = lines
    .map((l, i) => `<text x="72" y="${300 + i * 66}" font-family="${FONT}" font-size="56" font-weight="800" fill="#fff">${escapeXml(l)}</text>`)
    .join("");
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="1200" height="630">
    ${artSvg(theme, 1200, 630, { iconX: 1010, iconY: 330, iconSize: 200 })}
    <rect width="1200" height="630" fill="#000" opacity="0.18"/>
    <rect x="72" y="190" rx="22" width="${category.length * 15 + 48}" height="44" fill="#fff" opacity="0.2"/>
    <text x="96" y="220" font-family="${FONT}" font-size="22" font-weight="700" fill="#fff" letter-spacing="2">${escapeXml(category.toUpperCase())}</text>
    ${titleSvg}
    <text x="152" y="96" font-family="${FONT}" font-size="34" font-weight="800" fill="#fff">AI Fitness</text>
  </svg>`;
  await sharp(Buffer.from(svg))
    .composite([{ input: logo, top: 58, left: 72 }])
    .jpeg({ quality: 86, mozjpeg: true })
    .toFile(path.join(ogDir, `${slug}.jpg`));
}

/** The site's own share image: dark brand backdrop, headline and three real screenshots. */
async function siteOg(logo) {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="1200" height="630">
    <defs>
      <radialGradient id="g1" cx="0.2" cy="0.1" r="0.7"><stop offset="0" stop-color="#4c5dff" stop-opacity="0.75"/><stop offset="1" stop-color="#4c5dff" stop-opacity="0"/></radialGradient>
      <radialGradient id="g2" cx="0.85" cy="0.25" r="0.6"><stop offset="0" stop-color="#966eff" stop-opacity="0.6"/><stop offset="1" stop-color="#966eff" stop-opacity="0"/></radialGradient>
      <radialGradient id="g3" cx="0.6" cy="1" r="0.6"><stop offset="0" stop-color="#22d3ee" stop-opacity="0.35"/><stop offset="1" stop-color="#22d3ee" stop-opacity="0"/></radialGradient>
      <linearGradient id="txt" x1="0" x2="1"><stop offset="0" stop-color="#8f9bff"/><stop offset="0.5" stop-color="#c4b5ff"/><stop offset="1" stop-color="#7ee6ff"/></linearGradient>
    </defs>
    <rect width="1200" height="630" fill="#07071a"/>
    <rect width="1200" height="630" fill="url(#g1)"/><rect width="1200" height="630" fill="url(#g2)"/><rect width="1200" height="630" fill="url(#g3)"/>
    <text x="146" y="104" font-family="${FONT}" font-size="34" font-weight="800" fill="#fff">AI Fitness</text>
    <text x="70" y="236" font-family="${FONT}" font-size="60" font-weight="800" fill="#fff">Your</text>
    <text x="70" y="308" font-family="${FONT}" font-size="60" font-weight="800" fill="url(#txt)">AI personal trainer,</text>
    <text x="70" y="380" font-family="${FONT}" font-size="60" font-weight="800" fill="#fff">in your pocket.</text>
    <text x="70" y="448" font-family="${FONT}" font-size="26" fill="#c3c5e0">Workout plans · Nutrition · Sleep · AI Coach</text>
    <rect x="70" y="490" rx="24" width="250" height="48" fill="#4c5dff"/>
    <text x="96" y="522" font-family="${FONT}" font-size="22" font-weight="700" fill="#fff">Android &amp; iPhone</text>
  </svg>`;

  const phone = async (key, height) => {
    const width = Math.round(height / 2);
    const radius = Math.round(width * 0.11);
    const pad = Math.round(width * 0.035);
    const screen = await sharp(path.join(root, "public", "screenshots", `${key}-720.webp`))
      .resize(width - pad * 2, height - pad * 2)
      .composite([
        {
          input: Buffer.from(
            `<svg width="${width - pad * 2}" height="${height - pad * 2}"><rect width="100%" height="100%" rx="${radius - pad}" fill="#fff"/></svg>`,
          ),
          blend: "dest-in",
        },
      ])
      .png()
      .toBuffer();
    const frame = Buffer.from(
      `<svg width="${width}" height="${height}"><rect width="100%" height="100%" rx="${radius}" fill="#15151f"/><rect x="1" y="1" width="${width - 2}" height="${height - 2}" rx="${radius}" fill="none" stroke="#ffffff" stroke-opacity="0.18"/></svg>`,
    );
    return sharp(frame).composite([{ input: screen, top: pad, left: pad }]).png().toBuffer();
  };

  const back = 470;
  const front = 540;
  await sharp(Buffer.from(svg))
    .composite([
      { input: logo, top: 64, left: 70 },
      { input: await phone("coach", back), top: 120, left: 720 },
      { input: await phone("workouts", back), top: 120, left: 960 },
      { input: await phone("home", front), top: 70, left: 815 },
    ])
    .jpeg({ quality: 86, mozjpeg: true })
    .toFile(path.join(root, "public", "og.jpg"));
}

await mkdir(coverDir, { recursive: true });
await mkdir(ogDir, { recursive: true });
const logo = await sharp(path.join(root, "public", "logo.png")).resize(60, 60).png().toBuffer();

const files = (await readdir(articlesDir)).filter((f) => f.endsWith(".md"));
await Promise.all(
  files.map(async (file) => {
    const slug = file.replace(/\.md$/, "");
    const { data } = matter(await readFile(path.join(articlesDir, file), "utf8"));
    const theme = themes[data.theme] ? data.theme : "steps";
    await cover(slug, theme);
    await articleOg(slug, theme, data.title, data.category ?? "Article", logo);
    console.log(`images ${slug} (${theme})`);
  }),
);
await siteOg(logo);
console.log("images og.jpg");
