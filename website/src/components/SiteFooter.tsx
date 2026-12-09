import Link from "next/link";
import { footerNav, site } from "@/lib/site";
import { MailIcon } from "./icons";
import { Logo } from "./Logo";

export function SiteFooter() {
  const year = new Date().getFullYear();
  return (
    <footer className="mt-auto border-t border-line bg-white">
      <div className="container-page grid gap-12 py-14 md:grid-cols-[1.4fr_repeat(3,1fr)]">
        <div className="max-w-xs">
          <Link href="/" className="flex items-center gap-2.5">
            <Logo size={34} />
            <span className="text-lg font-extrabold tracking-tight">{site.name}</span>
          </Link>
          <p className="mt-4 text-[0.95rem] leading-7 text-muted">
            Personal workout plans, nutrition, sleep and an AI coach in one app for Android and iPhone.
          </p>
          <a
            href={`mailto:${site.supportEmail}`}
            className="mt-4 inline-flex items-center gap-2 text-[0.95rem] font-semibold text-brand-600 hover:text-brand-700"
          >
            <MailIcon width={17} height={17} /> {site.supportEmail}
          </a>
          <p className="mt-4 text-[0.8rem] leading-6 text-muted">
            {site.name} gives general fitness guidance and is not medical advice.
          </p>
        </div>
        {footerNav.map((group) => (
          <nav key={group.title} aria-label={group.title}>
            <h2 className="text-sm font-bold tracking-wide text-ink uppercase">{group.title}</h2>
            <ul className="mt-4 space-y-3">
              {group.items.map((item) => (
                <li key={item.href}>
                  {item.href.startsWith("mailto:") ? (
                    <a href={item.href} className="text-[0.95rem] text-muted transition hover:text-brand-600">
                      {item.label}
                    </a>
                  ) : (
                    <Link href={item.href} className="text-[0.95rem] text-muted transition hover:text-brand-600">
                      {item.label}
                    </Link>
                  )}
                </li>
              ))}
            </ul>
          </nav>
        ))}
      </div>
      <div className="border-t border-line">
        <div className="container-page flex flex-col gap-2 py-6 text-sm text-muted sm:flex-row sm:items-center sm:justify-between">
          <p>
            © {year} {site.company}. All rights reserved.
          </p>
          <p>
            Powered by{" "}
            <a href={site.companyUrl} rel="noopener" className="font-semibold text-ink hover:text-brand-600">
              {site.companyBrand}
            </a>
          </p>
        </div>
      </div>
    </footer>
  );
}
