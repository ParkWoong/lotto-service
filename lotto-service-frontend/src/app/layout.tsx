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
        <nav>
          <Link href={routes.home}>{messages.home}</Link>{" "}
          <Link href={routes.chat}>{messages.chat}</Link>
        </nav>
        {children}
        <footer>
          <p>{messages.probability}</p>
        </footer>
      </body>
    </html>
  );
}
