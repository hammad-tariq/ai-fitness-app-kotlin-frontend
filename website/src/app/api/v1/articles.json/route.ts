import { getArticles } from "@/lib/articles";
import { FEED_VERSION, feedSummary } from "@/lib/feed";
import { site } from "@/lib/site";

// Written to out/api/v1/articles.json at build time.
export const dynamic = "force-static";

export function GET() {
  return Response.json({
    version: FEED_VERSION,
    generatedAt: new Date().toISOString(),
    site: { name: site.name, url: site.url },
    articles: getArticles().map(feedSummary),
  });
}
