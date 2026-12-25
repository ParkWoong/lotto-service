import type { Game, GameKey } from "./api-contract";
import type { Lang } from "./messages";

export const drawStatsLimit = 5;
export const pickCounts = [1, 2, 3, 4, 5];
export const maxNameLength = 20;
export const chatLimits = { nickname: 12, message: 200 };
export const rankColumns = [1, 2, 3, 4, 5];

// 헤더 탭 순서. 백엔드에 게임이 없는 나라는 "준비 중" 페이지로 보인다.
export const countries = ["korea", "japan", "usa", "australia"] as const;
export type CountryKey = (typeof countries)[number];
// 나라로 들어가면 그 나라 언어 페이지로 간다 (한국 ko · 일본 ja · 미국 · 호주 en). 언어 전환으로 바꿀 수 있다.
export const countryLang: Record<CountryKey, Lang> = { korea: "ko", japan: "ja", usa: "en", australia: "en" };
export const isCountryKey = (value: string): value is CountryKey => (countries as readonly string[]).includes(value);

// public/lotto-icons 의 로고. 없는 게임은 글자 엠블럼으로 보인다.
export const gameIcons: Partial<Record<GameKey, string>> = {
  powerball: "/lotto-icons/powerball.svg",
  megamillions: "/lotto-icons/megamillions.svg",
};

export const routes = {
  home: (lang: string) => `/${lang}`,
  chat: (lang: string) => `/${lang}/chat`,
  privacy: (lang: string) => `/${lang}/privacy`,
  country: (lang: string, country: string) => `/${lang}/${country}`,
  game: (lang: string, { country, game }: Pick<Game, "country" | "game">) => `/${lang}/${country}/${game}`,
  draw: (lang: string, { country, game }: Pick<Game, "country" | "game">, drawDate: string) =>
    `/${lang}/${country}/${game}/draws/${drawDate}`,
};

// 검색엔진에 알리는 절대 주소의 기준. 배포 때 NEXT_PUBLIC_SITE_URL로 정한다.
export const siteUrl = process.env.NEXT_PUBLIC_SITE_URL ?? "http://localhost:3000";

// AdSense (A§10). 클라이언트 ID가 없으면 스크립트를, 슬롯 ID가 없으면 광고 칸을 넣지 않는다.
export const adClient = process.env.NEXT_PUBLIC_ADSENSE_CLIENT;
export const adSlot = process.env.NEXT_PUBLIC_ADSENSE_SLOT;
export const adScriptUrl = `https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=${adClient}`;

const gameApi = ({ country, game }: Pick<Game, "country" | "game">) => `/api/${country}/${game}`;

export const apiPaths = {
  games: "/api/games",
  drawStats: ({ game }: Game) => `/api/stats/draws?game=${game}&limit=${drawStatsLimit}`,
  latest: (game: Game) => `${gameApi(game)}/draws/latest`,
  picks: (game: Game) => `${gameApi(game)}/picks`,
  recommendations: (game: Game) => `${gameApi(game)}/recommendations`,
  draw: (game: Game, drawDate: string) => `${gameApi(game)}/draws/${drawDate}`,
  drawDates: (game: Game) => `${gameApi(game)}/draws`,
};

export const chatPath = "/ws/chat";

export function chatUrl({ protocol, host }: Pick<Location, "protocol" | "host">) {
  return process.env.NEXT_PUBLIC_CHAT_WS_URL || `${protocol === "https:" ? "wss:" : "ws:"}//${host}${chatPath}`;
}
