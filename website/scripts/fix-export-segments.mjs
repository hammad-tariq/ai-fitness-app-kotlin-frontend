// Works around a Next.js static-export bug on Windows.
//
// The client router prefetches files named like /features/__next.features.__PAGE__.txt, but
// when `next build` runs on Windows the export joins the segment path with "\" instead of
// "/", so the file is written as /features/__next.features/__PAGE__.txt and every prefetch
// 404s. This script moves each such file to the name the router asks for. On macOS and
// Linux there is nothing to fix and it does nothing.
import fs from "node:fs";
import path from "node:path";

const outDir = path.resolve(import.meta.dirname, "..", "out");

function filesIn(dir) {
  return fs.readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const full = path.join(dir, entry.name);
    return entry.isDirectory() ? filesIn(full) : [full];
  });
}

let moved = 0;
function walk(dir) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (!entry.isDirectory()) continue;
    const full = path.join(dir, entry.name);
    if (entry.name.startsWith("__next.")) {
      for (const file of filesIn(full)) {
        const dotted = path.relative(full, file).split(path.sep).join(".");
        fs.renameSync(file, path.join(dir, `${entry.name}.${dotted}`));
        moved++;
      }
      fs.rmSync(full, { recursive: true, force: true });
    } else if (entry.name !== "_next") {
      walk(full);
    }
  }
}

if (fs.existsSync(outDir)) {
  walk(outDir);
  if (moved > 0) console.log(`fix-export-segments: moved ${moved} prefetch files`);
}
