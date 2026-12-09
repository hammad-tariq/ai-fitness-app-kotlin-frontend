import Link from "next/link";
import type { ArticleSummary } from "@/lib/articles";
import { formatDate } from "@/lib/site";

export function ArticleCard({ article, priority = false }: { article: ArticleSummary; priority?: boolean }) {
  return (
    <article className="group relative flex flex-col overflow-hidden rounded-3xl bg-white ring-1 ring-line transition duration-300 hover:-translate-y-1 hover:shadow-[0_24px_50px_-24px_rgb(30_30_80/0.35)] hover:ring-brand-200">
      <div className="aspect-[16/9] overflow-hidden bg-brand-50">
        {/* eslint-disable-next-line @next/next/no-img-element -- pre-sized WebP cover */}
        <img
          src={article.cover.src}
          alt={article.cover.alt}
          width={article.cover.width}
          height={article.cover.height}
          loading={priority ? "eager" : "lazy"}
          decoding="async"
          className="h-full w-full object-cover transition duration-500 group-hover:scale-[1.03]"
        />
      </div>
      <div className="flex flex-1 flex-col p-6">
        <p className="text-[0.8rem] font-semibold tracking-wide text-brand-600 uppercase">{article.category}</p>
        <h3 className="mt-2 text-xl leading-snug font-bold tracking-tight text-ink text-balance">
          <Link href={`/articles/${article.slug}`} className="after:absolute after:inset-0 focus-visible:outline-none">
            {article.title}
          </Link>
        </h3>
        <p className="mt-3 line-clamp-3 text-[0.98rem] leading-7 text-muted">{article.description}</p>
        <p className="mt-auto pt-5 text-sm text-muted">
          <time dateTime={article.publishedAt}>{formatDate(article.publishedAt)}</time>
          <span aria-hidden> · </span>
          {article.readingMinutes} min read
        </p>
      </div>
    </article>
  );
}
