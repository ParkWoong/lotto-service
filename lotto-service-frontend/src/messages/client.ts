"use client";

import { useParams } from "next/navigation";
import { defaultLang, getMessages, isLang } from ".";

// 클라이언트 컴포넌트용: 주소의 /[lang] 값으로 사전을 고른다.
export function useMessages() {
  const { lang } = useParams<{ lang: string }>();
  return getMessages(isLang(lang) ? lang : defaultLang);
}
