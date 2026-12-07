import type { Metadata } from "next";
import { langs, type Lang } from "./messages";

// rest = 언어 뒤 경로("" · "/usa" · "/usa/powerball" …). 같은 페이지의 다른 언어를 검색엔진에 알린다.
export function alternates(lang: Lang, rest: string): Metadata["alternates"] {
  return {
    canonical: `/${lang}${rest}`,
    languages: {
      ...Object.fromEntries(langs.map((value) => [value, `/${value}${rest}`])),
      "x-default": rest || "/",
    },
  };
}
