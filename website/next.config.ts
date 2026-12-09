import type { NextConfig } from "next";

/**
 * The site is exported as plain static files (the `out` folder) and served by Firebase
 * Hosting: no server, so pages load straight from the CDN.
 */
const nextConfig: NextConfig = {
  output: "export",
  // Images are already optimized at build time (see scripts/), so Next serves them as-is.
  images: { unoptimized: true },
  // `/privacy` is written as `privacy.html`; firebase.json's cleanUrls serves it without `.html`.
  trailingSlash: false,
  reactStrictMode: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
