import { NextResponse, type NextRequest } from "next/server";
import { defaultLang, isLang, langs } from "./messages";

// 언어 없는 주소(/, /usa …)는 브라우저 언어에 맞는 /ko · /ja · /en 으로 보낸다.
function preferredLang(request: NextRequest) {
  const accepted = (request.headers.get("accept-language") ?? "")
    .split(",")
    .map((part) => part.split(";")[0].trim().slice(0, 2).toLowerCase());
  return accepted.find(isLang) ?? (accepted.length && accepted[0] ? "en" : defaultLang);
}

export function proxy(request: NextRequest) {
  const { pathname } = request.nextUrl;
  if (langs.some((lang) => pathname === `/${lang}` || pathname.startsWith(`/${lang}/`))) {
    return;
  }
  request.nextUrl.pathname = `/${preferredLang(request)}${pathname === "/" ? "" : pathname}`;
  return NextResponse.redirect(request.nextUrl);
}

export const config = {
  // API 프록시 · Next 내부 파일 · 정적 파일(점이 있는 경로)은 건너뛴다.
  matcher: ["/((?!api|_next|.*\\..*).*)"],
};
