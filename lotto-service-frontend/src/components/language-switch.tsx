"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useMessages } from "@/messages/client";
import { langs, type Lang } from "@/messages";

// 언어 이름은 그 언어 자체로 적는다 (어느 페이지에서든 자기 언어를 찾을 수 있게).
const names: Record<Lang, string> = { ko: "한국어", ja: "日本語", en: "English" };

export default function LanguageSwitch() {
  const messages = useMessages();
  const rest = usePathname().split("/").slice(2).join("/");
  return (
    <nav className="language-switch" aria-label={messages.languageNav}>
      {langs.map((value) => (
        <Link
          key={value}
          href={`/${value}${rest ? `/${rest}` : ""}`}
          hrefLang={value}
          lang={value}
          aria-current={value === messages.lang ? "true" : undefined}
        >
          {names[value]}
        </Link>
      ))}
    </nav>
  );
}
