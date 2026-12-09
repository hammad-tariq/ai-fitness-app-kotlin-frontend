import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { ArticleCard } from "@/components/ArticleCard";
import { JsonLd } from "@/components/JsonLd";
import { StoreButtons } from "@/components/StoreButtons";
import { getArticle, getArticles, summarize } from "@/lib/articles";
import { healthDisclaimer } from "@/lib/feed";
import { absoluteUrl, formatDate, site } from "@/lib/site";

export const dynamicParams = false;

export function generateStaticParams() {
  return getArticles().map((article) => ({ slug: article.slug }));
}

export async function generateMetadata(props: PageProps<"/articles/[slug]">): Promise<Metadata> {
  const { slug } = await props.params;
  const article = getArticle(slug);
  if (!article) return {};
  const og = `/og/articles/${article.slug}.jpg`;
  return {
    title: article.title,
    description: article.description,
    keywords: article.tags,
    authors: [{ name: article.author }],
    alternates: { canonical: `/articles/${article.slug}` },
    openGraph: {
      type: "article",
      url: `/articles/${article.slug}`,
      title: article.title,
      description: article.description,
      publishedTime: article.publishedAt,
      modifiedTime: article.updatedAt,
      section: article.category,
      tags: article.tags,
      images: [{ url: og, width: 1200, height: 630, alt: article.title }],
    },
    twitter: { card: "summary_large_image", title: article.title, description: article.description, images: [og] },
  };
}

export default async function ArticlePage(props: PageProps<"/articles/[slug]">) {
  const { slug } = await props.params;
  const article = getArticle(slug);
  if (!article) notFound();

  const sections = article.headings.filter((h) => h.level === 2);
  const others = getArticles().filter((a) => a.slug !== article.slug);
  const related = [
    ...others.filter((a) => a.theme === article.theme),
    ...others.filter((a) => a.theme !== article.theme),
  ]
    .slice(0, 3)
    .map(summarize);
  const url = absoluteUrl(`/articles/${article.slug}`);

  const jsonLd = [
    {
      "@context": "https://schema.org",
      "@type": "Article",
      headline: article.title,
      description: article.description,
      image: [absoluteUrl(`/og/articles/${article.slug}.jpg`), absoluteUrl(article.cover.src)],
      datePublished: article.publishedAt,
      dateModified: article.updatedAt,
      articleSection: article.category,
      keywords: article.tags.join(", "),
      wordCount: article.markdown.split(/\s+/).length,
      author: { "@type": "Organization", name: article.author, url: site.url },
      publisher: {
        "@type": "Organization",
        name: site.company,
        logo: { "@type": "ImageObject", url: absoluteUrl("/logo.png") },
      },
      mainEntityOfPage: { "@type": "WebPage", "@id": url },
    },
    {
      "@context": "https://schema.org",
      "@type": "BreadcrumbList",
      itemListElement: [
        { "@type": "ListItem", position: 1, name: "Home", item: site.url },
        { "@type": "ListItem", position: 2, name: "Articles", item: absoluteUrl("/articles") },
        { "@type": "ListItem", position: 3, name: article.title, item: url },
      ],
    },
  ];

  return (
    <>
      <article>
        <header className="relative overflow-hidden border-b border-line bg-white">
          <div
            aria-hidden
            className="pointer-events-none absolute inset-0 bg-[radial-gradient(60%_80%_at_50%_0%,rgb(76_93_255/0.10),transparent_70%)]"
          />
          <div className="container-page relative pt-10 pb-12 sm:pt-14">
            <div className="max-w-3xl">
              <nav aria-label="Breadcrumb" className="text-sm text-muted">
                <ol className="flex flex-wrap items-center gap-2">
                  <li>
                    <Link href="/" className="hover:text-ink">
                      Home
                    </Link>
                  </li>
                  <li aria-hidden>/</li>
                  <li>
                    <Link href="/articles" className="hover:text-ink">
                      Articles
                    </Link>
                  </li>
                  <li aria-hidden>/</li>
                  <li className="font-medium text-ink">{article.category}</li>
                </ol>
              </nav>
              <h1 className="mt-6 text-[2.2rem] leading-[1.08] font-extrabold tracking-tight text-balance sm:text-5xl">
                {article.title}
              </h1>
              <p className="mt-5 text-lg leading-8 text-pretty text-muted sm:text-xl">{article.description}</p>
              <p className="mt-6 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-muted">
                <span className="font-semibold text-ink">{article.author}</span>
                <span aria-hidden>·</span>
                <time dateTime={article.publishedAt}>{formatDate(article.publishedAt)}</time>
                <span aria-hidden>·</span>
                <span>{article.readingMinutes} min read</span>
              </p>
            </div>
          </div>
        </header>

        <div className="container-page">
          <div className="grid gap-12 py-10 sm:py-14 lg:grid-cols-[minmax(0,1fr)_240px] lg:gap-16">
            <div className="min-w-0">
              <div className="max-w-3xl">
                {/* eslint-disable-next-line @next/next/no-img-element -- pre-sized WebP cover */}
                <img
                  src={article.cover.src}
                  alt={article.cover.alt}
                  width={article.cover.width}
                  height={article.cover.height}
                  fetchPriority="high"
                  className="aspect-[16/9] w-full rounded-4xl object-cover shadow-[0_30px_60px_-30px_rgb(30_30_80/0.4)]"
                />
              </div>
              <div className="prose-page mt-6 max-w-3xl" dangerouslySetInnerHTML={{ __html: article.html }} />

              <aside className="mt-12 max-w-3xl rounded-3xl bg-surface p-6 text-[0.95rem] leading-7 text-muted ring-1 ring-line">
                <strong className="text-ink">Health note.</strong> {healthDisclaimer}
              </aside>

              <section
                aria-label={`Get ${site.name}`}
                className="hero-glow relative isolate mt-8 max-w-3xl overflow-hidden rounded-4xl p-8 text-white sm:p-10"
              >
                <div aria-hidden className="grid-fade absolute inset-0 -z-10" />
                <p className="text-2xl font-bold tracking-tight">Put it into practice with {site.name}</p>
                <p className="mt-3 max-w-lg text-[1.02rem] leading-7 text-[#c3c5e0]">
                  A plan built around your goal, guided workouts, step and sleep tracking, and an AI coach. All in one
                  app, with more articles like this one.
                </p>
                <StoreButtons className="mt-7" />
              </section>
            </div>

            {sections.length > 2 && (
              <aside className="hidden lg:sticky lg:top-24 lg:block lg:self-start">
                <p className="text-[0.8rem] font-semibold tracking-wide text-muted uppercase">In this article</p>
                <nav aria-label="In this article" className="mt-4">
                  <ol className="space-y-1 border-l border-line">
                    {sections.map((h) => (
                      <li key={h.id}>
                        <a
                          href={`#${h.id}`}
                          className="-ml-px block border-l border-transparent py-1.5 pl-4 text-[0.92rem] leading-6 text-muted transition hover:border-brand-500 hover:text-ink"
                        >
                          {h.text}
                        </a>
                      </li>
                    ))}
                  </ol>
                </nav>
              </aside>
            )}
          </div>
        </div>
      </article>

      {related.length > 0 && (
        <section className="border-t border-line bg-white py-16 sm:py-20" aria-labelledby="related-title">
          <div className="container-page">
            <h2 id="related-title" className="text-2xl font-bold tracking-tight sm:text-3xl">
              Keep reading
            </h2>
            <div className="mt-8 grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
              {related.map((a) => (
                <ArticleCard key={a.slug} article={a} />
              ))}
            </div>
          </div>
        </section>
      )}

      <JsonLd data={jsonLd} />
    </>
  );
}
