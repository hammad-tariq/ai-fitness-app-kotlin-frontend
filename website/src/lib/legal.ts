import fs from "node:fs";
import path from "node:path";
import { renderMarkdown } from "./articles";
import { formatDate, site } from "./site";

export type LegalDoc = "privacy" | "terms";

/**
 * The legal texts are Markdown files in content/legal, with {{placeholders}} for the values in
 * src/lib/site.ts, so the company name, emails and dates are set in one place.
 */
export function getLegalDoc(doc: LegalDoc) {
  const source = fs.readFileSync(path.join(process.cwd(), "content", "legal", `${doc}.md`), "utf8");
  const values: Record<string, string> = {
    appName: site.name,
    company: site.company,
    companyAddress: site.companyAddress ? ` (${site.companyAddress})` : "",
    companyAddressPlain: site.companyAddress ? `, or by post to ${site.companyAddress}` : "",
    supportEmail: site.supportEmail,
    privacyEmail: site.privacyEmail,
    siteUrl: site.url.replace(/^https?:\/\//, ""),
    minimumAge: String(site.minimumAge),
    deletionDays: String(site.deletionDays),
    logRetentionDays: String(site.logRetentionDays),
    appIdLocation: site.appIdLocation,
    governingLaw: site.governingLaw
      ? `the laws of ${site.governingLaw}`
      : `the laws of the country in which ${site.company} is established`,
  };
  const filled = source.replace(/\{\{(\w+)\}\}/g, (match, key: string) => {
    if (!(key in values)) throw new Error(`content/legal/${doc}.md: unknown placeholder ${match}`);
    return values[key];
  });
  return { ...renderMarkdown(filled), updated: formatDate(site.legalUpdated), updatedIso: site.legalUpdated };
}
