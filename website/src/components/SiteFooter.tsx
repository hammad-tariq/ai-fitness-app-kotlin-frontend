import Link from "next/link";
import { footerNav, site } from "@/lib/site";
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
          <p>{site.name} gives general fitness guidance and is not medical advice.</p>
        </div>
      </div>
    </footer>
  );
}
