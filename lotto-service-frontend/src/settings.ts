import type { Country, Game, GameKey } from "./api-contract";

export const drawStatsLimit = 5;
export const pickCounts = [1, 2, 3, 4, 5];
export const maxNameLength = 20;
export const chatLimits = { nickname: 12, message: 200 };
export const rankColumns = [1, 2, 3, 4, 5];
// 번호 하늘 격자 한 줄의 별 수, 게임이 없는 나라의 빈 하늘 크기
export const skyColumns = 10;
export const emptySkySize = 45;

// 헤더 탭 순서. 백엔드에 게임이 없는 나라는 "준비 중" 페이지로 보인다.
export const countries = ["korea", "japan", "usa", "australia"] as const;
export type CountryKey = (typeof countries)[number];
export const isCountryKey = (value: string): value is CountryKey => (countries as readonly string[]).includes(value);
export const hasSource = (country: string): country is Country => country === "japan" || country === "usa";

// public/lotto-icons 의 로고. 없는 게임은 글자 엠블럼으로 보인다.
export const gameIcons: Partial<Record<GameKey, string>> = {
  powerball: "/lotto-icons/powerball.svg",
  megamillions: "/lotto-icons/megamillions.svg",
};

export const routes = {
  home: "/",
  chat: "/chat",
  country: (country: string) => `/${country}`,
  game: ({ country, game }: Game) => `/${country}/${game}`,
};

const gameApi = ({ country, game }: Game) => `/api/${country}/${game}`;

export const apiPaths = {
  games: "/api/games",
  drawStats: ({ game }: Game) => `/api/stats/draws?game=${game}&limit=${drawStatsLimit}`,
  latest: (game: Game) => `${gameApi(game)}/draws/latest`,
  picks: (game: Game) => `${gameApi(game)}/picks`,
  recommendations: (game: Game) => `${gameApi(game)}/recommendations`,
};

export const chatUrl = process.env.NEXT_PUBLIC_CHAT_WS_URL ?? "ws://localhost:8080/ws/chat";
