import Link from "next/link";
import { ArticleCard } from "@/components/ArticleCard";
import { FaqList } from "@/components/FaqList";
import {
  ArrowRightIcon,
  ChatIcon,
  CheckIcon,
  FlameIcon,
  FootprintsIcon,
  LockIcon,
  MicIcon,
  PhoneIcon,
  ShieldIcon,
  SparklesIcon,
  TrashIcon,
  ClockIcon,
  SpeakerIcon,
} from "@/components/icons";
import { JsonLd } from "@/components/JsonLd";
import { Phone } from "@/components/Phone";
import { StoreButtons } from "@/components/StoreButtons";
import { ButtonLink, Eyebrow, SectionHeading } from "@/components/ui";
import { getArticles, summarize } from "@/lib/articles";
import { allFaqs, homeFaqIds } from "@/lib/faq";
import { features } from "@/lib/features";
import { screens, type ScreenKey } from "@/lib/screens";
import { absoluteUrl, site } from "@/lib/site";

const steps: { screen: ScreenKey; title: string; text: string }[] = [
  {
    screen: "assessment",
    title: "Tell us about you",
    text: "Your goal, body, experience, diet, sleep and the days you can train. It takes about two minutes.",
  },
  {
    screen: "plan",
    title: "Get your plan",
    text: "RepWeave builds a weekly training plan around your answers and puts it on your Home screen.",
  },
  {
    screen: "player",
    title: "Train with guidance",
    text: "Press start. Videos show each move, the timer counts every set and rest, and a voice keeps you on pace.",
  },
];

const gallery: ScreenKey[] = ["home", "workouts", "program", "player", "coach", "nutrition", "weight", "sleep", "assessment", "plan"];

const privacyPoints = [
  {
    icon: PhoneIcon,
    title: "No sign-up",
    text: "No name, email or password. Open the app and start.",
  },
  {
    icon: LockIcon,
    title: "Kept on your phone",
    text: "Your profile, steps, weight and workout history are stored on your device.",
  },
  {
    icon: ShieldIcon,
    title: "No ads, never sold",
    text: "There are no ads in the app, and we do not sell your data.",
  },
  {
    icon: TrashIcon,
    title: "Delete any time",
    text: "Remove what is on your phone and on our servers whenever you like.",
  },
];

export default function HomePage() {
  const latest = getArticles().slice(0, 3).map(summarize);
  const homeFaqs = homeFaqIds.map((id) => allFaqs.find((f) => f.id === id)!);

  const appJsonLd = {
    "@context": "https://schema.org",
    "@type": "MobileApplication",
    name: site.appName,
    alternateName: site.name,
    description: site.description,
    url: site.url,
    image: absoluteUrl("/og.jpg"),
    applicationCategory: "HealthApplication",
    applicationSubCategory: "Fitness",
    operatingSystem: "Android, iOS",
    screenshot: gallery.slice(0, 6).map((key) => absoluteUrl(`/screenshots/${key}-720.webp`)),
    featureList: features.map((f) => f.name).join(", "),
    publisher: { "@type": "Organization", name: site.company, url: site.companyUrl },
    ...(site.playStoreUrl || site.appStoreUrl
      ? { downloadUrl: [site.playStoreUrl, site.appStoreUrl].filter(Boolean) }
      : {}),
  };

  return (
    <>
      {/* ───────────── Hero ───────────── */}
      <section className="hero-glow relative isolate overflow-hidden text-white">
        <div aria-hidden className="grid-fade absolute inset-0 -z-10" />
        <div className="container-page grid items-center gap-12 pt-14 sm:pt-20 lg:grid-cols-[1.05fr_1fr] lg:gap-6 lg:pt-24">
          <div className="text-center lg:pb-32 lg:text-left">
            <Eyebrow tone="dark">
              <SparklesIcon width={15} height={15} /> For Android &amp; iPhone
            </Eyebrow>
            <h1 className="mt-6 text-[2.55rem] leading-[1.04] font-extrabold tracking-tight text-balance sm:text-6xl lg:text-[4.05rem]">
              Your <span className="text-gradient">AI personal trainer</span>, in your pocket.
            </h1>
            <p className="mx-auto mt-6 max-w-xl text-lg leading-8 text-pretty text-[#c3c5e0] lg:mx-0">
              A plan built around your goal, guided workouts with video, and an AI coach that answers back. Plus
              steps, weight, meals, food scanning and sleep, all in one app.
            </p>
            <StoreButtons className="mt-9 justify-center lg:justify-start" />
            <ul className="mt-8 flex flex-wrap justify-center gap-x-6 gap-y-2.5 text-[0.92rem] text-[#a9acd0] lg:justify-start">
              {["No sign-up needed", "No wearable needed", "No ads"].map((item) => (
                <li key={item} className="flex items-center gap-2">
                  <span className="grid size-5 place-items-center rounded-full bg-white/10 text-[#9fe8c8]">
                    <CheckIcon width={13} height={13} />
                  </span>
                  {item}
                </li>
              ))}
            </ul>
          </div>

          {/* Phones rise out of the bottom edge of the hero. */}
          <div className="relative mx-auto h-[400px] w-full max-w-[540px] sm:h-[560px] lg:h-[640px]">
            <div className="absolute top-[70px] left-[2%] w-[38%] -rotate-[7deg] opacity-90 sm:top-[90px]">
              <Phone screen="workouts" sizes="(min-width: 1024px) 210px, 38vw" />
            </div>
            <div className="absolute top-[70px] right-[2%] w-[38%] rotate-[7deg] opacity-90 sm:top-[90px]">
              <Phone screen="weight" sizes="(min-width: 1024px) 210px, 38vw" />
            </div>
            <div className="absolute top-0 left-1/2 w-[52%] -translate-x-1/2">
              <Phone screen="home" priority sizes="(min-width: 1024px) 290px, 52vw" />
            </div>

            <div className="animate-float absolute top-[22%] -left-2 hidden items-center gap-3 rounded-2xl bg-[#0c0c2e]/80 px-4 py-3 shadow-[0_18px_40px_-12px_rgb(0_0_0/0.6)] ring-1 ring-white/15 backdrop-blur-md sm:flex lg:-left-10">
              <span className="grid size-10 place-items-center rounded-xl bg-action text-white">
                <FootprintsIcon width={20} height={20} />
              </span>
              <span className="text-left leading-tight">
                <span className="block text-[0.72rem] text-[#b9bbd6]">Today</span>
                <span className="block font-bold">7,842 steps</span>
              </span>
            </div>
            <div className="animate-float-slow absolute top-[48%] -right-2 hidden items-center gap-3 rounded-2xl bg-[#0c0c2e]/80 px-4 py-3 shadow-[0_18px_40px_-12px_rgb(0_0_0/0.6)] ring-1 ring-white/15 backdrop-blur-md sm:flex lg:-right-8">
              <span className="grid size-10 place-items-center rounded-xl bg-[#7c5cff] text-white">
                <ChatIcon width={20} height={20} />
              </span>
              <span className="text-left leading-tight">
                <span className="block text-[0.72rem] text-[#b9bbd6]">AI Coach</span>
                <span className="block font-bold">Ask me anything</span>
              </span>
            </div>
            <div className="animate-float absolute bottom-[14%] left-[6%] hidden items-center gap-3 rounded-2xl bg-[#0c0c2e]/80 px-4 py-3 shadow-[0_18px_40px_-12px_rgb(0_0_0/0.6)] ring-1 ring-white/15 backdrop-blur-md [animation-delay:-3s] sm:flex">
              <span className="grid size-10 place-items-center rounded-xl bg-coral text-white">
                <FlameIcon width={20} height={20} />
              </span>
              <span className="text-left leading-tight">
                <span className="block text-[0.72rem] text-[#b9bbd6]">Full Body Workout</span>
                <span className="block font-bold">13 min · 5 moves</span>
              </span>
            </div>
          </div>
        </div>
      </section>

      {/* ───────────── Features ───────────── */}
      <section className="py-24 sm:py-32" aria-labelledby="features-title">
        <div className="container-page">
          <div id="features-title">
            <SectionHeading
              eyebrow="Features"
              title={
                <>
                  One app for your <span className="text-gradient-brand">whole routine</span>
                </>
              }
              intro="Training, steps, food, water, sleep and coaching usually take five different apps. RepWeave puts them together, so every part of your day pulls in the same direction."
            />
          </div>
          <ul className="mt-16 grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {features.map((f) => (
              <li key={f.id}>
                <Link
                  href={`/features#${f.id}`}
                  className="group flex h-full flex-col rounded-3xl bg-white p-7 ring-1 ring-line transition duration-300 hover:-translate-y-1 hover:shadow-[0_24px_50px_-24px_rgb(30_30_80/0.3)] hover:ring-brand-200"
                >
                  <span className={`grid size-12 place-items-center rounded-2xl ${f.tint}`}>
                    <f.icon width={24} height={24} />
                  </span>
                  <h3 className="mt-6 text-xl font-bold tracking-tight text-ink">{f.name}</h3>
                  <p className="mt-2.5 text-[0.98rem] leading-7 text-muted">{f.summary}</p>
                  <span className="mt-auto inline-flex items-center gap-1.5 pt-5 text-[0.92rem] font-semibold text-brand-600">
                    Learn more
                    <ArrowRightIcon width={16} height={16} className="transition group-hover:translate-x-0.5" />
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        </div>
      </section>

      {/* ───────────── How it works ───────────── */}
      <section className="relative overflow-hidden bg-white py-24 sm:py-32" aria-labelledby="how-title">
        <div aria-hidden className="absolute inset-x-0 top-0 h-px bg-linear-to-r from-transparent via-line to-transparent" />
        <div className="container-page">
          <div id="how-title">
            <SectionHeading
              eyebrow="How it works"
              title="From first tap to first workout in minutes"
              intro="No forms to fill in on a website and no account to create. Everything happens in the app."
            />
          </div>
          <ol className="mt-16 grid gap-14 md:grid-cols-3 md:gap-8">
            {steps.map((step, i) => (
              <li key={step.screen} className="flex flex-col items-center text-center">
                <div className="relative w-[62%] max-w-[230px] md:w-[78%]">
                  <div aria-hidden className="absolute -inset-6 -z-0 rounded-full bg-brand-100/60 blur-3xl" />
                  <Phone screen={step.screen} className="relative" sizes="(min-width: 768px) 230px, 62vw" />
                </div>
                <span className="mt-9 grid size-10 place-items-center rounded-full bg-brand-500 text-[0.95rem] font-bold text-white shadow-[0_8px_20px_-6px_rgb(76_93_255/0.8)]">
                  {i + 1}
                </span>
                <h3 className="mt-4 text-xl font-bold tracking-tight">{step.title}</h3>
                <p className="mt-2 max-w-xs text-[0.98rem] leading-7 text-muted">{step.text}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {/* ───────────── AI Coach spotlight ───────────── */}
      <section className="py-24 sm:py-32" aria-labelledby="coach-title">
        <div className="container-page">
          <div className="hero-glow relative isolate overflow-hidden rounded-5xl px-6 pt-14 sm:px-12 lg:grid lg:grid-cols-[1.1fr_1fr] lg:items-center lg:gap-10 lg:px-16 lg:pt-0">
            <div aria-hidden className="grid-fade absolute inset-0 -z-10" />
            <div className="lg:py-20">
              <Eyebrow tone="dark">
                <ChatIcon width={15} height={15} /> AI Coach
              </Eyebrow>
              <h2 id="coach-title" className="mt-5 text-[2rem] leading-[1.1] font-extrabold tracking-tight text-balance text-white sm:text-5xl">
                A coach that is awake when you are
              </h2>
              <p className="mt-5 max-w-lg text-lg leading-8 text-[#c3c5e0]">
                Ask for a quick workout when you only have 20 minutes, a high-protein breakfast idea, or how to get
                back on track after a week off. Answers arrive in seconds, day or night.
              </p>
              <ul className="mt-8 grid gap-4 sm:grid-cols-2">
                {[
                  { icon: MicIcon, text: "Speak instead of typing" },
                  { icon: SparklesIcon, text: "Suggested plans to start from" },
                  { icon: ClockIcon, text: "Conversation history saved" },
                  { icon: SpeakerIcon, text: "Replies read aloud" },
                ].map(({ icon: Icon, text }) => (
                  <li key={text} className="flex items-center gap-3 text-[0.98rem] font-medium text-white">
                    <span className="grid size-9 shrink-0 place-items-center rounded-xl bg-white/10 ring-1 ring-white/15">
                      <Icon width={18} height={18} />
                    </span>
                    {text}
                  </li>
                ))}
              </ul>
              <p className="mt-8 text-sm leading-6 text-[#8f92b8]">
                The AI Coach shares general fitness information. It can make mistakes and is not a substitute for
                medical advice.
              </p>
            </div>
            <div className="relative mx-auto mt-12 h-[420px] w-[68%] max-w-[300px] sm:h-[520px] lg:mt-14 lg:h-[560px]">
              <Phone screen="coach" sizes="(min-width: 1024px) 300px, 68vw" />
            </div>
          </div>
        </div>
      </section>

      {/* ───────────── Screens gallery ───────────── */}
      <section className="overflow-hidden bg-white py-24 sm:py-32" aria-labelledby="screens-title">
        <div className="container-page">
          <div id="screens-title">
            <SectionHeading
              eyebrow="Take a look"
              title="Designed to be easy on busy days"
              intro="Big, clear numbers. One tap to start. Swipe through the app."
            />
          </div>
        </div>
        <ul
          className="snap-rail mt-14 flex gap-6 overflow-x-auto px-[max(1.25rem,calc((100vw-72rem)/2+2rem))] pb-6"
          aria-label="App screenshots"
        >
          {gallery.map((key) => (
            <li key={key} className="w-[min(62vw,250px)] shrink-0">
              <Phone screen={key} sizes="250px" />
              <p className="mt-4 text-center text-[0.95rem] font-semibold text-ink">{screens[key].label}</p>
            </li>
          ))}
        </ul>
      </section>

      {/* ───────────── Privacy ───────────── */}
      <section className="py-24 sm:py-32" aria-labelledby="privacy-title">
        <div className="container-page grid gap-12 lg:grid-cols-[1fr_1.3fr] lg:items-center">
          <div id="privacy-title">
            <SectionHeading
              align="left"
              eyebrow="Privacy"
              title="Your health is personal. We treat it that way."
              intro="RepWeave collects only what a feature needs to work, and keeps as much as it can on your phone."
            />
            <div className="mt-8 flex flex-wrap gap-3">
              <ButtonLink href="/privacy" variant="ghost">
                Read the Privacy Policy
              </ButtonLink>
            </div>
          </div>
          <ul className="grid gap-5 sm:grid-cols-2">
            {privacyPoints.map(({ icon: Icon, title, text }) => (
              <li key={title} className="rounded-3xl bg-white p-7 ring-1 ring-line">
                <span className="grid size-11 place-items-center rounded-2xl bg-mint/25 text-[#14895c]">
                  <Icon width={22} height={22} />
                </span>
                <h3 className="mt-5 text-lg font-bold tracking-tight">{title}</h3>
                <p className="mt-2 text-[0.98rem] leading-7 text-muted">{text}</p>
              </li>
            ))}
          </ul>
        </div>
      </section>

      {/* ───────────── Articles ───────────── */}
      {latest.length > 0 && (
        <section className="bg-white py-24 sm:py-32" aria-labelledby="articles-title">
          <div className="container-page">
            <div className="flex flex-col items-start justify-between gap-6 sm:flex-row sm:items-end">
              <div id="articles-title">
                <SectionHeading
                  align="left"
                  eyebrow="Articles"
                  title="Learn as you go"
                  intro="Short, practical guides on training, nutrition and recovery. You can read them in the app too."
                />
              </div>
              <ButtonLink href="/articles" variant="ghost">
                All articles
              </ButtonLink>
            </div>
            <div className="mt-14 grid gap-6 md:grid-cols-3">
              {latest.map((article) => (
                <ArticleCard key={article.slug} article={article} />
              ))}
            </div>
          </div>
        </section>
      )}

      {/* ───────────── FAQ ───────────── */}
      <section className="py-24 sm:py-32" aria-labelledby="faq-title">
        <div className="container-page grid gap-12 lg:grid-cols-[1fr_1.5fr]">
          <div id="faq-title">
            <SectionHeading
              align="left"
              eyebrow="FAQ"
              title="Questions, answered"
              intro={
                <>
                  More answers and troubleshooting tips are on our{" "}
                  <Link href="/support" className="font-semibold text-brand-600 underline-offset-4 hover:underline">
                    support page
                  </Link>
                  .
                </>
              }
            />
          </div>
          <FaqList items={homeFaqs} />
        </div>
      </section>

      {/* ───────────── Download ───────────── */}
      <section id="download" className="scroll-mt-20 pb-24 sm:pb-32" aria-labelledby="download-title">
        <div className="container-page">
          <div className="relative isolate overflow-hidden rounded-5xl bg-linear-to-br from-brand-500 via-[#6a4dff] to-action px-6 py-16 text-center text-white sm:px-12 sm:py-20">
            <div aria-hidden className="grid-fade absolute inset-0 -z-10 opacity-70" />
            <div aria-hidden className="absolute -top-24 -right-24 -z-10 size-72 rounded-full bg-white/15 blur-3xl" />
            <div aria-hidden className="absolute -bottom-28 -left-20 -z-10 size-80 rounded-full bg-[#22d3ee]/30 blur-3xl" />
            <h2 id="download-title" className="mx-auto max-w-2xl text-[2rem] leading-[1.1] font-extrabold tracking-tight text-balance sm:text-5xl">
              Your plan is two minutes away
            </h2>
            <p className="mx-auto mt-5 max-w-xl text-lg leading-8 text-white/85">
              Download {site.name} for Android or iPhone, answer a few questions, and start your first workout today.
            </p>
            <StoreButtons className="mt-9 justify-center" />
          </div>
        </div>
      </section>

      <JsonLd data={appJsonLd} />
    </>
  );
}
