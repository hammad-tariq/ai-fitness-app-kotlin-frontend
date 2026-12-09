import Link from "next/link";
import { ArrowRightIcon } from "./icons";

/** Small label above a section title. */
export function Eyebrow({ children, tone = "light" }: { children: React.ReactNode; tone?: "light" | "dark" }) {
  return (
    <p
      className={`inline-flex items-center gap-2 rounded-full px-3.5 py-1.5 text-[0.8rem] font-semibold tracking-wide uppercase ${
        tone === "dark" ? "bg-white/10 text-[#c9cdff] ring-1 ring-white/15" : "bg-brand-50 text-brand-600"
      }`}
    >
      {children}
    </p>
  );
}

export function SectionHeading({
  eyebrow,
  title,
  intro,
  align = "center",
  tone = "light",
  as: Tag = "h2",
}: {
  eyebrow?: string;
  title: React.ReactNode;
  intro?: React.ReactNode;
  align?: "center" | "left";
  tone?: "light" | "dark";
  as?: "h1" | "h2";
}) {
  return (
    <div className={align === "center" ? "mx-auto max-w-3xl text-center" : "max-w-2xl"}>
      {eyebrow && <Eyebrow tone={tone}>{eyebrow}</Eyebrow>}
      <Tag
        className={`mt-4 text-[2rem] leading-[1.1] font-extrabold tracking-tight text-balance sm:text-5xl ${
          tone === "dark" ? "text-white" : "text-ink"
        }`}
      >
        {title}
      </Tag>
      {intro && (
        <p className={`mt-5 text-lg leading-8 text-pretty ${tone === "dark" ? "text-[#b9bbd6]" : "text-muted"}`}>{intro}</p>
      )}
    </div>
  );
}

export function ButtonLink({
  href,
  children,
  variant = "primary",
}: {
  href: string;
  children: React.ReactNode;
  variant?: "primary" | "ghost" | "light";
}) {
  const styles = {
    primary:
      "bg-brand-500 text-white shadow-[0_12px_30px_-10px_rgb(76_93_255/0.9)] hover:bg-brand-600 hover:shadow-[0_14px_34px_-10px_rgb(76_93_255/1)]",
    ghost: "text-ink ring-1 ring-line hover:bg-white hover:ring-brand-200",
    light: "bg-white text-ink hover:bg-brand-50",
  }[variant];
  return (
    <Link
      href={href}
      className={`group inline-flex items-center gap-2 rounded-full px-6 py-3.5 text-[0.98rem] font-semibold transition ${styles}`}
    >
      {children}
      <ArrowRightIcon width={18} height={18} className="transition group-hover:translate-x-0.5" />
    </Link>
  );
}

/** Page title block used by the inner pages (features, support, legal, articles). */
export function PageHero({
  eyebrow,
  title,
  intro,
  children,
}: {
  eyebrow?: string;
  title: React.ReactNode;
  intro?: React.ReactNode;
  children?: React.ReactNode;
}) {
  return (
    <section className="relative overflow-hidden border-b border-line bg-white">
      <div aria-hidden className="pointer-events-none absolute inset-0 bg-[radial-gradient(60%_80%_at_50%_0%,rgb(76_93_255/0.10),transparent_70%)]" />
      <div className="container-page relative py-16 sm:py-20">
        <SectionHeading as="h1" eyebrow={eyebrow} title={title} intro={intro} />
        {children}
      </div>
    </section>
  );
}
