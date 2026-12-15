import type { Metadata } from "next";
import Link from "next/link";
import { MailIcon, PhoneIcon, ShieldIcon, TrashIcon } from "@/components/icons";
import { PageHero } from "@/components/ui";
import { site } from "@/lib/site";

export const metadata: Metadata = {
  title: "Delete your data",
  description: `How to delete your ${site.name} data from your phone and from our servers, what is deleted, and how long it takes.`,
  alternates: { canonical: "/delete-data" },
  openGraph: { url: "/delete-data" },
};

const subject = encodeURIComponent(`Delete my ${site.name} data`);
const body = encodeURIComponent(
  `Please delete all data linked to my ${site.name} app ID.\n\nApp ID: \nPhone: Android / iPhone\n`,
);
const mailto = `mailto:${site.privacyEmail}?subject=${subject}&body=${body}`;

export default function DeleteDataPage() {
  return (
    <>
      <PageHero
        eyebrow="Your data"
        title="Delete your data"
        intro={`${site.name} has no accounts, so deleting your data takes two simple steps: one on your phone and, if you used the online features, one request to us.`}
      />

      <div className="container-page max-w-4xl py-14 sm:py-20">
        <ol className="grid gap-6">
          <li className="rounded-4xl bg-white p-7 ring-1 ring-line sm:p-9">
            <div className="flex items-start gap-5">
              <span className="grid size-12 shrink-0 place-items-center rounded-2xl bg-brand-50 text-brand-600">
                <PhoneIcon width={24} height={24} />
              </span>
              <div>
                <p className="text-sm font-semibold text-brand-600">Step 1</p>
                <h2 className="mt-1 text-2xl font-bold tracking-tight">Delete the data on your phone</h2>
                <p className="mt-3 text-[1.02rem] leading-7 text-muted">
                  Your assessment answers, plan, steps, weight, workouts and water intake are stored on your phone.
                  Uninstalling the app deletes them. The profile summary sent with AI Coach messages is stored with
                  your conversations on our servers, so step 2 deletes it.
                </p>
                <div className="mt-5 grid gap-4 sm:grid-cols-2">
                  <div className="rounded-2xl bg-surface p-5 ring-1 ring-line">
                    <p className="font-semibold">Android</p>
                    <p className="mt-1.5 text-[0.95rem] leading-6 text-muted">
                      Settings › Apps › {site.appName} › Storage › <strong className="text-ink">Clear storage</strong>, or
                      uninstall the app.
                    </p>
                  </div>
                  <div className="rounded-2xl bg-surface p-5 ring-1 ring-line">
                    <p className="font-semibold">iPhone</p>
                    <p className="mt-1.5 text-[0.95rem] leading-6 text-muted">
                      Touch and hold the {site.name} icon, then tap <strong className="text-ink">Remove App</strong> ›{" "}
                      <strong className="text-ink">Delete App</strong>.
                    </p>
                  </div>
                </div>
              </div>
            </div>
          </li>

          <li className="rounded-4xl bg-white p-7 ring-1 ring-line sm:p-9">
            <div className="flex items-start gap-5">
              <span className="grid size-12 shrink-0 place-items-center rounded-2xl bg-coral/20 text-[#d2484b]">
                <TrashIcon width={24} height={24} />
              </span>
              <div>
                <p className="text-sm font-semibold text-brand-600">Step 2</p>
                <h2 className="mt-1 text-2xl font-bold tracking-tight">Ask us to delete the data on our servers</h2>
                <p className="mt-3 text-[1.02rem] leading-7 text-muted">
                  If you used the AI Coach, the food scanner, meal planning, recipes or sleep tracking, some of your
                  data is stored on our servers, linked to a random app ID. <strong className="text-ink">Do this
                  before you uninstall</strong>, because the app ID is on your phone.
                </p>
                <ol className="mt-5 list-decimal space-y-2 pl-5 text-[1.02rem] leading-7 text-ink marker:font-semibold marker:text-brand-500">
                  <li>
                    In {site.name}, open <strong>{site.appIdLocation}</strong> and copy your app ID.
                  </li>
                  <li>
                    Email it to{" "}
                    <a href={mailto} className="font-semibold text-brand-600 underline-offset-4 hover:underline">
                      {site.privacyEmail}
                    </a>{" "}
                    with the subject &ldquo;Delete my {site.name} data&rdquo;.
                  </li>
                  <li>We confirm by email once your data has been deleted.</li>
                </ol>
                <a
                  href={mailto}
                  className="mt-7 inline-flex items-center gap-2 rounded-full bg-brand-500 px-6 py-3.5 font-semibold text-white shadow-[0_12px_30px_-10px_rgb(76_93_255/0.9)] transition hover:bg-brand-600"
                >
                  <MailIcon width={18} height={18} /> Email a deletion request
                </a>
              </div>
            </div>
          </li>
        </ol>

        <section className="mt-12 rounded-4xl bg-brand-50 p-7 sm:p-9" aria-labelledby="what-deleted">
          <div className="flex items-start gap-5">
            <span className="grid size-12 shrink-0 place-items-center rounded-2xl bg-white text-brand-600">
              <ShieldIcon width={24} height={24} />
            </span>
            <div>
              <h2 id="what-deleted" className="text-2xl font-bold tracking-tight">
                What we delete, and when
              </h2>
              <ul className="mt-4 list-disc space-y-2 pl-5 text-[1.02rem] leading-7 text-ink marker:text-brand-400">
                <li>Your AI Coach conversations and feedback</li>
                <li>Your food scans and their photos</li>
                <li>Your meal plans, recipes and recipe photos</li>
                <li>Your sleep logs, ratings and sleep settings</li>
              </ul>
              <p className="mt-4 text-[1.02rem] leading-7 text-muted">
                We delete this data within {site.deletionDays} days of your request. Server logs, which hold IP
                addresses and request times but not this content, are deleted automatically within{" "}
                {site.logRetentionDays} days. We keep something longer only if the law requires it. Read more in our{" "}
                <Link href="/privacy" className="font-semibold text-brand-600 underline-offset-4 hover:underline">
                  Privacy Policy
                </Link>
                .
              </p>
            </div>
          </div>
        </section>
      </div>
    </>
  );
}
