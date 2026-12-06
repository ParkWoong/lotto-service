import type { Game } from "./api-contract";

export const drawStatsLimit = 10;
export const pickCounts = [1, 2, 3, 4, 5];
export const maxNameLength = 20;
export const chatLimits = { nickname: 12, message: 200 };
export const rankColumns = [1, 2, 3, 4, 5];

export const routes = {
  home: "/",
  chat: "/chat",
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
