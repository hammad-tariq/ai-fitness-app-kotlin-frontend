import type { Metadata } from "next";
import { LegalPage } from "@/components/LegalPage";
import { site } from "@/lib/site";

export const metadata: Metadata = {
  title: "Privacy Policy",
  description: `How ${site.name} handles your information: what stays on your phone, what our servers receive and why, the permissions the app asks for, and your rights.`,
  alternates: { canonical: "/privacy" },
  openGraph: { url: "/privacy" },
};

export default function PrivacyPage() {
  return (
    <LegalPage
      doc="privacy"
      title="Privacy Policy"
      intro={`What ${site.name} collects, why, and the choices you have, in plain language.`}
    />
  );
}
