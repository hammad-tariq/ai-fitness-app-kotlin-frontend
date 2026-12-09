import type { Article, ArticleSummary } from "./articles";
import { absoluteUrl, site } from "./site";

/**
 * The article feed the Android and iOS apps read. Version 1 is a stable contract: add fields
 * freely, but do not rename or remove any without moving to /api/v2.
 */
export const FEED_VERSION = 1;

export const healthDisclaimer =
  "This article is general information, not medical advice. Talk to a doctor before starting a new exercise or diet plan, especially if you have a health condition.";

export function feedSummary(article: ArticleSummary) {
  return {
    slug: article.slug,
    title: article.title,
    description: article.description,
    category: article.category,
    theme: article.theme,
    tags: article.tags,
    author: article.author,
    publishedAt: article.publishedAt,
    updatedAt: article.updatedAt,
    readingMinutes: article.readingMinutes,
    cover: {
      url: absoluteUrl(article.cover.src),
      alt: article.cover.alt,
      width: article.cover.width,
      height: article.cover.height,
    },
    webUrl: absoluteUrl(`/articles/${article.slug}`),
    detailUrl: absoluteUrl(`/api/v1/articles/${article.slug}.json`),
  };
}

/** HTML with site-relative links made absolute, so they also work inside the apps. */
function absoluteLinks(html: string): string {
  return html.replace(/(href|src)="\/(?!\/)/g, `$1="${site.url}/`);
}

export function feedDetail(article: Article) {
  return {
    version: FEED_VERSION,
    ...feedSummary(article),
    disclaimer: healthDisclaimer,
    headings: article.headings,
    blocks: article.blocks,
    markdown: article.markdown,
    html: absoluteLinks(article.html),
  };
}
