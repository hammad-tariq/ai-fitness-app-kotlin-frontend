import type { Metadata } from "next";
import Link from "next/link";
import { ArticleCard } from "@/components/ArticleCard";
import { PageHero } from "@/components/ui";
import { getArticles, summarize } from "@/lib/articles";
import { formatDate, site } from "@/lib/site";

export const metadata: Metadata = {
  title: "Articles: training, nutrition, sleep and recovery",
  description: `Practical, research-based guides from ${site.name} on walking, strength training, eating well, sleep and recovery. Read them here or in the app.`,
  alternates: { canonical: "/articles" },
  openGraph: { url: "/articles" },
};

export default function ArticlesPage() {
  const articles = getArticles().map(summarize);
  const [featured, ...rest] = articles;

  return (
    <>
      <PageHero
        eyebrow="Articles"
        title="Learn as you go"
        intro="Short, practical guides on training, nutrition, sleep and recovery, based on current research. Every article is in the app too."
      />

      <div className="container-page py-14 sm:py-20">
        {featured && (
          <article className="group relative grid overflow-hidden rounded-4xl bg-white ring-1 ring-line transition duration-300 hover:shadow-[0_30px_60px_-30px_rgb(30_30_80/0.35)] hover:ring-brand-200 lg:grid-cols-[1.15fr_1fr]">
            <div className="aspect-[16/9] overflow-hidden bg-brand-50 lg:aspect-auto">
              {/* eslint-disable-next-line @next/next/no-img-element -- pre-sized WebP cover */}
              <img
                src={featured.cover.src}
                alt={featured.cover.alt}
                width={featured.cover.width}
                height={featured.cover.height}
                fetchPriority="high"
                className="h-full w-full object-cover transition duration-500 group-hover:scale-[1.02]"
              />
            </div>
            <div className="flex flex-col justify-center p-7 sm:p-10">
              <p className="text-[0.8rem] font-semibold tracking-wide text-brand-600 uppercase">
                Latest · {featured.category}
              </p>
              <h2 className="mt-3 text-[1.75rem] leading-tight font-extrabold tracking-tight text-balance sm:text-[2.1rem]">
                <Link href={`/articles/${featured.slug}`} className="after:absolute after:inset-0">
                  {featured.title}
                </Link>
              </h2>
              <p className="mt-4 text-[1.02rem] leading-7 text-muted">{featured.description}</p>
              <p className="mt-6 text-sm text-muted">
                <time dateTime={featured.publishedAt}>{formatDate(featured.publishedAt)}</time>
                <span aria-hidden> · </span>
                {featured.readingMinutes} min read
              </p>
            </div>
          </article>
        )}

        {rest.length > 0 && (
          <div className="mt-8 grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
            {rest.map((article) => (
              <ArticleCard key={article.slug} article={article} />
            ))}
          </div>
        )}
      </div>
    </>
  );
}
