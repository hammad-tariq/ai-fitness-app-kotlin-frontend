import type { Metadata } from "next";
import { ButtonLink } from "@/components/ui";

export const metadata: Metadata = {
  title: "Page not found",
  robots: { index: false },
};

export default function NotFound() {
  return (
    <section className="hero-glow relative isolate overflow-hidden text-white">
      <div aria-hidden className="grid-fade absolute inset-0 -z-10" />
      <div className="container-page flex min-h-[60vh] flex-col items-center justify-center py-24 text-center">
        <p className="text-gradient text-8xl font-extrabold tracking-tight sm:text-9xl">404</p>
        <h1 className="mt-6 text-3xl font-extrabold tracking-tight sm:text-4xl">This page skipped leg day</h1>
        <p className="mt-4 max-w-md text-lg leading-8 text-[#c3c5e0]">
          We could not find the page you were looking for. It may have moved, or the link may be wrong.
        </p>
        <div className="mt-9 flex flex-wrap justify-center gap-3">
          <ButtonLink href="/" variant="light">
            Back to home
          </ButtonLink>
        </div>
      </div>
    </section>
  );
}
