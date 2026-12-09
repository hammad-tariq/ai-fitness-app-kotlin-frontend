import Link from "next/link";
import { mainNav, site } from "@/lib/site";
import { CloseIcon, MenuIcon } from "./icons";
import { Logo } from "./Logo";
import { MenuDetails } from "./MenuDetails";

/**
 * Sticky header. The mobile menu is a <details> element, so it works without JavaScript.
 */
export function SiteHeader() {
  return (
    <header className="sticky top-0 z-50 border-b border-line/70 bg-white/80 backdrop-blur-xl supports-[backdrop-filter]:bg-white/65">
      <div className="container-page flex h-16 items-center justify-between gap-6">
        <Link href="/" className="flex items-center gap-2.5 rounded-lg" aria-label={`${site.name} home`}>
          <Logo size={34} />
          <span className="text-[1.05rem] font-extrabold tracking-tight">{site.name}</span>
        </Link>

        <nav aria-label="Main" className="hidden items-center gap-1 md:flex">
          {mainNav.map((item) => (
            <Link
              key={item.href}
              href={item.href}
              className="rounded-full px-4 py-2 text-[0.95rem] font-medium text-muted transition hover:bg-brand-50 hover:text-ink"
            >
              {item.label}
            </Link>
          ))}
          <Link
            href="/#download"
            className="ml-2 rounded-full bg-brand-500 px-5 py-2.5 text-[0.95rem] font-semibold text-white shadow-[0_8px_24px_-8px_rgb(76_93_255/0.8)] transition hover:bg-brand-600"
          >
            Get the app
          </Link>
        </nav>

        <MenuDetails className="group relative md:hidden">
          <summary
            className="flex size-10 cursor-pointer list-none items-center justify-center rounded-full text-ink hover:bg-brand-50 [&::-webkit-details-marker]:hidden"
            aria-label="Menu"
          >
            <MenuIcon className="group-open:hidden" />
            <CloseIcon className="hidden group-open:block" />
          </summary>
          <nav
            aria-label="Main"
            className="absolute right-0 mt-3 w-60 rounded-2xl border border-line bg-white p-2 shadow-[0_20px_50px_-15px_rgb(20_20_60/0.35)]"
          >
            {mainNav.map((item) => (
              <Link key={item.href} href={item.href} className="block rounded-xl px-4 py-3 font-medium text-ink hover:bg-brand-50">
                {item.label}
              </Link>
            ))}
            <Link href="/#download" className="mt-1 block rounded-xl bg-brand-500 px-4 py-3 text-center font-semibold text-white">
              Get the app
            </Link>
          </nav>
        </MenuDetails>
      </div>
    </header>
  );
}
