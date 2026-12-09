// Turns raw device screenshots (screenshots-src/*.png, 1080x2160 from the Android
// emulator) into the WebP files the site uses (public/screenshots/*.webp).
//
// - Repaints the status bar with a clean one (9:41, Wi-Fi, full battery), so stray
//   notification icons from the capture never reach the site.
// - Writes two widths per screen for srcset: 360 px and 720 px.
//
// Run with: npm run screenshots
import { mkdir, readdir } from "node:fs/promises";
import path from "node:path";
import sharp from "sharp";

const root = path.resolve(import.meta.dirname, "..");
const srcDir = path.join(root, "screenshots-src");
const outDir = path.join(root, "public", "screenshots");
const widths = [360, 720];
// Status bar height of the source captures (24 dp at 440 dpi, rounded up).
const statusBarHeight = 70;

function statusBarSvg(width, background) {
  return Buffer.from(`
<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${statusBarHeight}">
  <rect width="100%" height="100%" fill="${background}"/>
  <text x="72" y="48" font-family="Roboto, 'Segoe UI', Arial, sans-serif" font-size="38" font-weight="500" fill="#111114">9:41</text>
  <g transform="translate(${width - 196} 16)" fill="#111114">
    <path d="M0 14 A28 28 0 0 1 40 14 L34 20 A20 20 0 0 0 6 20 Z" opacity="0.95"/>
    <path d="M9 23 A15 15 0 0 1 31 23 L25 29 A7 7 0 0 0 15 29 Z"/>
    <circle cx="20" cy="33" r="4"/>
  </g>
  <g transform="translate(${width - 136} 15)">
    <rect x="0" y="0" width="62" height="34" rx="10" fill="#111114"/>
    <rect x="65" y="11" width="5" height="12" rx="2" fill="#111114"/>
  </g>
</svg>`);
}

async function processOne(file) {
  const name = path.basename(file, ".png");
  const input = sharp(path.join(srcDir, file));
  const { width } = await input.metadata();
  // The status bar's own background: a pixel between the clock and the icons.
  const { data } = await input
    .clone()
    .extract({ left: Math.round(width / 2), top: 6, width: 1, height: 1 })
    .raw()
    .toBuffer({ resolveWithObject: true });
  const background = `rgb(${data[0]},${data[1]},${data[2]})`;
  const cleaned = await input
    .clone()
    .composite([{ input: statusBarSvg(width, background), top: 0, left: 0 }])
    .png()
    .toBuffer();

  for (const w of widths) {
    await sharp(cleaned)
      .resize({ width: w })
      .webp({ quality: w > 400 ? 80 : 84, effort: 6 })
      .toFile(path.join(outDir, `${name}-${w}.webp`));
  }
  console.log(`screenshot ${name}: ${widths.map((w) => `${w}w`).join(", ")}`);
}

await mkdir(outDir, { recursive: true });
const files = (await readdir(srcDir)).filter((f) => f.endsWith(".png"));
await Promise.all(files.map(processOne));
