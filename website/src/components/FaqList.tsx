import { faqHtml, type Faq } from "@/lib/faq";
import { ChevronDownIcon } from "./icons";

/** Accordion built on <details>, so it opens without JavaScript and is searchable in the page. */
export function FaqList({ items }: { items: Faq[] }) {
  return (
    <div className="divide-y divide-line overflow-hidden rounded-3xl bg-white ring-1 ring-line">
      {items.map((faq) => (
        <details key={faq.id} id={faq.id} className="group scroll-mt-24">
          <summary className="flex cursor-pointer list-none items-start justify-between gap-6 px-6 py-5 text-left text-[1.05rem] font-semibold text-ink transition hover:bg-brand-50/50 sm:px-7 [&::-webkit-details-marker]:hidden">
            <span>{faq.question}</span>
            <ChevronDownIcon
              width={20}
              height={20}
              className="mt-1 shrink-0 text-muted transition duration-200 group-open:rotate-180 group-open:text-brand-500"
            />
          </summary>
          <div className="space-y-3 px-6 pb-6 text-[1rem] leading-7 text-muted sm:px-7 [&_a]:font-semibold [&_a]:text-brand-600 [&_a]:underline-offset-4 hover:[&_a]:underline [&_strong]:text-ink">
            {faq.answer.map((p, i) => (
              <p key={i} dangerouslySetInnerHTML={{ __html: faqHtml(p) }} />
            ))}
          </div>
        </details>
      ))}
    </div>
  );
}
