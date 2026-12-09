import { getArticle, getArticles } from "@/lib/articles";
import { feedDetail } from "@/lib/feed";

// One static file per article: out/api/v1/articles/<slug>.json
export const dynamic = "force-static";
export const dynamicParams = false;

export function generateStaticParams() {
  return getArticles().map((article) => ({ file: `${article.slug}.json` }));
}

export async function GET(_request: Request, ctx: RouteContext<"/api/v1/articles/[file]">) {
  const { file } = await ctx.params;
  const article = getArticle(file.replace(/\.json$/, ""));
  if (!article) return Response.json({ error: "Not found" }, { status: 404 });
  return Response.json(feedDetail(article));
}
