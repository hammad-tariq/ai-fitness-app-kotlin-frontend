import type { MetadataRoute } from "next";
import { getArticles } from "@/lib/articles";
import { absoluteUrl, site } from "@/lib/site";

export const dynamic = "force-static";

export default function sitemap(): MetadataRoute.Sitemap {
  const articles = getArticles();
  const newest = articles[0]?.updatedAt ?? site.legalUpdated;
  return [
    { url: absoluteUrl("/"), lastModified: newest, changeFrequency: "weekly", priority: 1 },
    { url: absoluteUrl("/features"), lastModified: newest, changeFrequency: "monthly", priority: 0.9 },
    { url: absoluteUrl("/articles"), lastModified: newest, changeFrequency: "weekly", priority: 0.8 },
    ...articles.map((a) => ({
      url: absoluteUrl(`/articles/${a.slug}`),
      lastModified: a.updatedAt,
      changeFrequency: "monthly" as const,
      priority: 0.7,
      images: [absoluteUrl(a.cover.src)],
    })),
    { url: absoluteUrl("/support"), lastModified: newest, changeFrequency: "monthly", priority: 0.6 },
    { url: absoluteUrl("/privacy"), lastModified: site.legalUpdated, changeFrequency: "yearly", priority: 0.3 },
    { url: absoluteUrl("/terms"), lastModified: site.legalUpdated, changeFrequency: "yearly", priority: 0.3 },
    { url: absoluteUrl("/delete-data"), lastModified: site.legalUpdated, changeFrequency: "yearly", priority: 0.3 },
  ];
}
