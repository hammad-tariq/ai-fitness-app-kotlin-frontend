import type { Metadata } from "next";
import { LegalPage } from "@/components/LegalPage";
import { site } from "@/lib/site";

export const metadata: Metadata = {
  title: "Terms of Service",
  description: `The terms for using the ${site.name} app for Android and iPhone, including health and safety guidance and how the AI features should be used.`,
  alternates: { canonical: "/terms" },
  openGraph: { url: "/terms" },
};

export default function TermsPage() {
  return (
    <LegalPage
      doc="terms"
      title="Terms of Service"
      intro={`The agreement between you and ${site.company} for using ${site.name}. Please read the health and safety section before you start training.`}
    />
  );
}
