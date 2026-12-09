import type { Metadata } from "next";
import { CheckIcon } from "@/components/icons";
import { Phone } from "@/components/Phone";
import { StoreButtons } from "@/components/StoreButtons";
import { PageHero } from "@/components/ui";
import { features, type Feature } from "@/lib/features";
import { site } from "@/lib/site";

export const metadata: Metadata = {
  title: "Features: workouts, AI coach, steps, nutrition and sleep",
  description:
    "Everything AI Fitness does: a personal training plan, guided video workouts, an AI coach, a step counter, weight tracking, meal planning, an AI food scanner, sleep tracking with a wake-up alarm, and progress in one place.",
  alternates: { canonical: "/features" },
  openGraph: { url: "/features" },
};

/** Soft colour wash behind each feature's phone, cycling through the brand palette. */
const washes = [
  "from-brand-200/70 via-lavender/40 to-transparent",
  "from-mint/50 via-sky/25 to-transparent",
  "from-coral/40 via-lavender/30 to-transparent",
  "from-sky/40 via-brand-100 to-transparent",
];

function FeatureVisual({ feature, index }: { feature: Feature; index: number }) {
  const wash = washes[index % washes.length];
  if (feature.screen) {
    return (
      <div className="relative mx-auto w-[64%] max-w-[300px]">
        <div aria-hidden className={`absolute -inset-[18%] rounded-full bg-radial ${wash} blur-2xl`} />
        <Phone screen={feature.screen} className="relative" sizes="(min-width: 1024px) 300px, 64vw" />
      </div>
    );
  }
  // Features without a screenshot of their own get an illustrated card.
  return (
    <div className="relative mx-auto w-full max-w-md">
      <div aria-hidden className={`absolute -inset-10 rounded-full bg-radial ${wash} blur-2xl`} />
      <div className="hero-glow relative overflow-hidden rounded-5xl p-10 text-white shadow-[0_40px_80px_-30px_rgb(20_20_60/0.5)]">
        <div aria-hidden className="grid-fade absolute inset-0" />
        <span className="relative grid size-20 place-items-center rounded-3xl bg-white/12 ring-1 ring-white/20">
          <feature.icon width={40} height={40} />
        </span>
        <p className="relative mt-8 text-2xl font-extrabold tracking-tight">{feature.name}</p>
        <ul className="relative mt-6 space-y-3">
          {feature.points.map((point) => (
            <li key={point} className="flex gap-3 rounded-2xl bg-white/8 px-4 py-3 text-[0.95rem] ring-1 ring-white/10">
              <CheckIcon width={18} height={18} className="mt-0.5 shrink-0 text-[#9fe8c8]" />
              {point}
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}

export default function FeaturesPage() {
  return (
    <>
      <PageHero
        eyebrow="Features"
        title={
          <>
            Everything you need to <span className="text-gradient-brand">get fitter</span>, in one app
          </>
        }
        intro={`${site.name} plans your training, guides every workout and keeps track of the things that make results stick: steps, food, water, weight and sleep.`}
      >
        <nav aria-label="Features on this page" className="mt-10 flex flex-wrap justify-center gap-2.5">
          {features.map((f) => (
            <a
              key={f.id}
              href={`#${f.id}`}
              className="inline-flex items-center gap-2 rounded-full bg-white px-4 py-2 text-[0.92rem] font-medium text-ink ring-1 ring-line transition hover:ring-brand-300"
            >
              <f.icon width={16} height={16} className="text-brand-500" />
              {f.name}
            </a>
          ))}
        </nav>
      </PageHero>

      <div className="py-10 sm:py-16">
        {features.map((feature, i) => {
          const flip = i % 2 === 1;
          return (
            <section
              key={feature.id}
              id={feature.id}
              aria-labelledby={`${feature.id}-title`}
              className="scroll-mt-20 py-14 sm:py-20"
            >
              <div className="container-page grid items-center gap-14 lg:grid-cols-2 lg:gap-20">
                <div className={flip ? "lg:order-2" : ""}>
                  <span className={`grid size-14 place-items-center rounded-2xl ${feature.tint}`}>
                    <feature.icon width={28} height={28} />
                  </span>
                  <p className="mt-6 text-[0.85rem] font-semibold tracking-wide text-brand-600 uppercase">{feature.name}</p>
                  <h2
                    id={`${feature.id}-title`}
                    className="mt-2 text-[1.9rem] leading-[1.12] font-extrabold tracking-tight text-balance sm:text-[2.6rem]"
                  >
                    {feature.title}
                  </h2>
                  <p className="mt-5 text-lg leading-8 text-muted">{feature.summary}</p>
                  <ul className="mt-8 space-y-3.5">
                    {feature.points.map((point) => (
                      <li key={point} className="flex gap-3 text-[1rem] leading-7 text-ink">
                        <span className="mt-0.5 grid size-6 shrink-0 place-items-center rounded-full bg-brand-50 text-brand-600">
                          <CheckIcon width={14} height={14} />
                        </span>
                        {point}
                      </li>
                    ))}
                  </ul>
                </div>
                <div className={flip ? "lg:order-1" : ""}>
                  <FeatureVisual feature={feature} index={i} />
                </div>
              </div>
            </section>
          );
        })}
      </div>

      <section className="pb-24 sm:pb-32" aria-labelledby="features-cta">
        <div className="container-page">
          <div className="hero-glow relative isolate overflow-hidden rounded-5xl px-6 py-16 text-center text-white sm:px-12">
            <div aria-hidden className="grid-fade absolute inset-0 -z-10" />
            <h2 id="features-cta" className="mx-auto max-w-2xl text-[2rem] leading-[1.1] font-extrabold tracking-tight text-balance sm:text-5xl">
              Ready when you are
            </h2>
            <p className="mx-auto mt-5 max-w-xl text-lg leading-8 text-[#c3c5e0]">
              {site.appStoreUrl || site.playStoreUrl
                ? `Download ${site.name} for Android or iPhone. Your plan is a few questions away.`
                : `${site.name} is coming to Android and iPhone. Your plan is a few questions away.`}
            </p>
            <StoreButtons className="mt-9 justify-center" />
          </div>
        </div>
      </section>
    </>
  );
}
