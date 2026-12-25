import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { lang } from "next/root-params";
import { Suspense } from "react";
import AdSlot from "@/components/ad-slot";
import CountryTabs from "@/components/country-tabs";
import LanguageSwitch from "@/components/language-switch";
import { isLang, langs } from "@/messages";
import { serverMessages } from "@/messages/server";
import { adClient, adSlot, adScriptUrl, routes, siteUrl } from "@/settings";
import "../globals.css";

export function generateStaticParams() {
  return langs.map((value) => ({ lang: value }));
}

export async function generateMetadata(): Promise<Metadata> {
  const messages = await serverMessages();
  return {
    metadataBase: new URL(siteUrl),
    title: { default: messages.title, template: `%s | ${messages.title}` },
    description: messages.tagline,
    openGraph: { siteName: messages.title, type: "website", locale: messages.lang },
  };
}

export default async function RootLayout({ children }: { children: React.ReactNode }) {
  const value = await lang();
  if (!value || !isLang(value)) {
    notFound();
  }
  const messages = await serverMessages();
  const ads = adClient && adSlot;
  return (
    <html lang={value}>
      <body>
        {/* next/script는 AdSense가 모르는 data-nscript 속성을 붙인다. React가 이 태그를 <head>로 올린다. */}
        {adClient && <script async src={adScriptUrl} crossOrigin="anonymous" />}
        <header className="topbar">
          <div className="shell topbar-inner">
            <Link href={routes.home(value)} className="wordmark">{messages.title}</Link>
            <Suspense><CountryTabs /></Suspense>
            <Suspense><LanguageSwitch /></Suspense>
          </div>
        </header>
        {ads && <AdSlot className="ad-rail ad-rail-left" label={messages.ad} />}
        {ads && <AdSlot className="ad-rail ad-rail-right" label={messages.ad} />}
        {children}
        {ads && <AdSlot className="ad-bottom" label={messages.ad} />}
        <footer className="site-footer">
          <div className="shell">
            <p>{messages.probability}</p>
          </div>
        </footer>
      </body>
    </html>
  );
}
