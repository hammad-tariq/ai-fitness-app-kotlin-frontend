import Link from "next/link";
import { getLegalDoc, type LegalDoc } from "@/lib/legal";
import { site } from "@/lib/site";
import { MailIcon } from "./icons";
import { PageHero } from "./ui";

function Toc({ sections }: { sections: { id: string; text: string }[] }) {
  return (
    <nav aria-label="On this page" className="mt-4 lg:max-h-[calc(100vh-10rem)] lg:overflow-y-auto lg:pr-2">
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
  );
}

/** Privacy Policy and Terms: title, a table of contents beside the text, and contact details. */
export function LegalPage({ doc, title, intro }: { doc: LegalDoc; title: string; intro: string }) {
  const { html, headings, updated, updatedIso } = getLegalDoc(doc);
  const sections = headings.filter((h) => h.level === 2);
  const email = doc === "privacy" ? site.privacyEmail : site.supportEmail;

  return (
    <>
      <PageHero eyebrow="Legal" title={title} intro={intro}>
        <p className="mt-6 text-center text-sm text-muted">
          Last updated <time dateTime={updatedIso}>{updated}</time>
        </p>
      </PageHero>
      <div className="container-page grid gap-12 py-14 sm:py-20 lg:grid-cols-[250px_minmax(0,1fr)] lg:gap-16">
        <aside className="lg:sticky lg:top-24 lg:self-start">
          {/* Collapsed on phones, always visible beside the text on large screens. */}
          <details className="rounded-3xl bg-white p-5 ring-1 ring-line lg:hidden">
            <summary className="cursor-pointer text-[0.95rem] font-semibold text-ink">On this page</summary>
            <Toc sections={sections} />
          </details>
          <div className="hidden lg:block">
            <p className="text-[0.8rem] font-semibold tracking-wide text-muted uppercase">On this page</p>
            <Toc sections={sections} />
          </div>
        </aside>
        <div className="min-w-0">
          <article className="prose-page max-w-3xl" dangerouslySetInnerHTML={{ __html: html }} />
          <div className="mt-14 flex max-w-3xl flex-col gap-4 rounded-3xl bg-brand-50 p-7 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <p className="font-bold text-ink">Questions about this page?</p>
              <p className="mt-1 text-[0.95rem] text-muted">Email us and a real person will get back to you.</p>
            </div>
            <a
              href={`mailto:${email}`}
              className="inline-flex items-center gap-2 rounded-full bg-brand-500 px-5 py-3 font-semibold text-white transition hover:bg-brand-600"
            >
              <MailIcon width={18} height={18} /> {email}
            </a>
          </div>
          <p className="mt-8 max-w-3xl text-sm text-muted">
            See also:{" "}
            {doc === "privacy" ? (
              <Link href="/terms" className="font-semibold text-brand-600 hover:underline">
                Terms of Service
              </Link>
            ) : (
              <Link href="/privacy" className="font-semibold text-brand-600 hover:underline">
                Privacy Policy
              </Link>
            )}
            {" · "}
            <Link href="/delete-data" className="font-semibold text-brand-600 hover:underline">
              Delete your data
            </Link>
          </p>
        </div>
      </div>
    </>
  );
}
