import type { Metadata } from "next";
import Link from "next/link";
import { FaqList } from "@/components/FaqList";
import { FileIcon, HelpIcon, MailIcon, TrashIcon } from "@/components/icons";
import { JsonLd } from "@/components/JsonLd";
import { PageHero } from "@/components/ui";
import { allFaqs, faqGroups, faqText } from "@/lib/faq";
import { site } from "@/lib/site";

export const metadata: Metadata = {
  title: "Support & FAQ",
  description: `Get help with ${site.name}: answers to common questions, fixes for step counting, alarms, reminders and voice input, and how to contact our support team.`,
  alternates: { canonical: "/support" },
  openGraph: { url: "/support" },
};

const supportMailto = `mailto:${site.supportEmail}?subject=${encodeURIComponent(`${site.name} support`)}&body=${encodeURIComponent(
  "Hi,\n\nWhat happened:\n\nWhat I expected:\n\nPhone model and Android or iOS version:\nApp version:\n",
)}`;

const quickLinks = [
  {
    icon: MailIcon,
    title: "Email support",
    text: "Tell us what happened and we will help.",
    href: supportMailto,
    label: site.supportEmail,
  },
  {
    icon: TrashIcon,
    title: "Delete your data",
    text: "Remove your data from your phone and our servers.",
    href: "/delete-data",
    label: "How to delete",
  },
  {
    icon: FileIcon,
    title: "Privacy & terms",
    text: "What we collect, and the terms for using the app.",
    href: "/privacy",
    label: "Privacy Policy",
  },
];

export default function SupportPage() {
  const faqJsonLd = {
    "@context": "https://schema.org",
    "@type": "FAQPage",
    mainEntity: allFaqs.map((faq) => ({
      "@type": "Question",
      name: faq.question,
      acceptedAnswer: { "@type": "Answer", text: faqText(faq) },
    })),
  };

  return (
    <>
      <PageHero
        eyebrow="Support"
        title="How can we help?"
        intro={`Answers to common questions about ${site.name} on Android and iPhone. Can't find what you need? Email us and a real person will reply.`}
      >
        <div className="mx-auto mt-10 grid max-w-4xl gap-4 sm:grid-cols-3">
          {quickLinks.map(({ icon: Icon, title, text, href, label }) => {
            const inner = (
              <>
                <span className="grid size-11 place-items-center rounded-2xl bg-brand-50 text-brand-600">
                  <Icon width={22} height={22} />
                </span>
                <span className="mt-4 block font-bold text-ink">{title}</span>
                <span className="mt-1 block text-[0.92rem] leading-6 text-muted">{text}</span>
                <span className="mt-3 block text-[0.92rem] font-semibold break-all text-brand-600">{label}</span>
              </>
            );
            const className =
              "block rounded-3xl bg-white p-6 text-left ring-1 ring-line transition hover:-translate-y-0.5 hover:shadow-[0_20px_40px_-24px_rgb(30_30_80/0.35)] hover:ring-brand-200";
            return href.startsWith("mailto:") ? (
              <a key={title} href={href} className={className}>
                {inner}
              </a>
            ) : (
              <Link key={title} href={href} className={className}>
                {inner}
              </Link>
            );
          })}
        </div>
      </PageHero>

      <div className="container-page grid gap-12 py-14 sm:py-20 lg:grid-cols-[230px_minmax(0,1fr)] lg:gap-16">
        <aside className="lg:sticky lg:top-24 lg:self-start">
          <nav aria-label="Help topics" className="flex gap-2 overflow-x-auto pb-2 lg:flex-col lg:gap-1 lg:overflow-visible">
            {faqGroups.map((group) => (
              <a
                key={group.id}
                href={`#${group.id}`}
                className="shrink-0 rounded-full bg-white px-4 py-2 text-[0.92rem] font-medium text-muted ring-1 ring-line transition hover:text-ink lg:rounded-xl lg:bg-transparent lg:ring-0 lg:hover:bg-white"
              >
                {group.title}
              </a>
            ))}
          </nav>
        </aside>

        <div className="min-w-0 space-y-14">
          {faqGroups.map((group) => (
            <section key={group.id} id={group.id} aria-labelledby={`${group.id}-title`} className="scroll-mt-24">
              <h2 id={`${group.id}-title`} className="mb-5 flex items-center gap-2.5 text-2xl font-bold tracking-tight">
                <HelpIcon width={22} height={22} className="text-brand-500" />
                {group.title}
              </h2>
              <FaqList items={group.items} />
            </section>
          ))}

          <section
            aria-labelledby="contact-title"
            className="hero-glow relative isolate overflow-hidden rounded-4xl p-8 text-white sm:p-10"
          >
            <div aria-hidden className="grid-fade absolute inset-0 -z-10" />
            <h2 id="contact-title" className="text-2xl font-bold tracking-tight sm:text-3xl">
              Still need help?
            </h2>
            <p className="mt-3 max-w-xl text-[1.02rem] leading-7 text-[#c3c5e0]">
              Email us with what happened, your phone model and your Android or iOS version. Screenshots help too.
            </p>
            <a
              href={supportMailto}
              className="mt-7 inline-flex items-center gap-2 rounded-full bg-white px-6 py-3.5 font-semibold text-ink transition hover:bg-brand-50"
            >
              <MailIcon width={18} height={18} /> {site.supportEmail}
            </a>
            <p className="mt-8 text-sm leading-6 text-[#8f92b8]">
              {site.name} is made by{" "}
              <a href={site.companyUrl} rel="noopener" className="font-semibold text-white hover:underline">
                {site.company}
              </a>
              <br />
              {site.companyAddress}
            </p>
          </section>
        </div>
      </div>

      <JsonLd data={faqJsonLd} />
    </>
  );
}
