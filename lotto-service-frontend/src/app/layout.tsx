import type { Metadata } from "next";
import Link from "next/link";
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
            <span className="wordmark">{messages.title}</span>
            <nav aria-label={messages.title}>
              <Link href={routes.home}>{messages.home}</Link>{" "}
              <Link href={routes.chat}>{messages.chat}</Link>
            </nav>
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
