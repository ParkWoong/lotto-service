import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import CountryTabs from "@/components/country-tabs";
import { messages } from "@/messages";
import { routes } from "@/settings";
import "./globals.css";

export const metadata: Metadata = {
  title: messages.title,
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="ko">
      <body>
        <header className="topbar">
          <div className="shell topbar-inner">
            <Link href={routes.home} className="wordmark">{messages.title}</Link>
            <Suspense><CountryTabs /></Suspense>
          </div>
        </header>
        {children}
        <footer className="site-footer">
          <div className="shell">
            <p>{messages.probability}</p>
          </div>
        </footer>
      </body>
    </html>
  );
}
