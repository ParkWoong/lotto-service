export type ApiError = { code: string; message: string };

export type Country = "japan" | "usa" | "korea" | "australia";
export type GameKey =
  | "loto6" | "loto7" | "powerball" | "megamillions" | "lotto645"
  | "saturdaylotto" | "ozlotto" | "powerballau" | "setforlife" | "weekdaywindfall";

type NumberRule = { min: number; max: number; count: number };

export type Game = {
  game: GameKey;
  country: Country;
  name: string;
  timezone: string;
  nextDrawDate: string;
  nextDrawAt: string;
  rule: {
    main: NumberRule;
    extra: NumberRule & { pool: "SAME" | "SEPARATE" };
    divisionCount: number;
  };
  buyLinks: { label: string; url: string }[];
  ready: boolean;
};

export type DrawRow = {
  drawDate: string;
  drawNo: number | null;
  totalPicks: number;
  ranks: number[];
  rank6Plus: number | null;
};

export type DrawStats = { game: GameKey; rows: DrawRow[] };

export type AiStats = {
  game: GameKey;
  drawCount: number;
  algorithms: {
    algorithm: "WEIGHTED_AI" | "RANDOM";
    picks: number;
    avgMatchedMain: number;
    avgMatchedExtra: number;
    ranks: number[];
  }[];
};

export type Numbers = { main: number[]; extra: number[] };

export type LatestDraw = Numbers & {
  game: GameKey;
  drawDate: string;
  drawNo: number | null;
  source: string;
};

export type DrawDetail = LatestDraw & { prevDrawDate: string | null; nextDrawDate: string | null };

export type DrawDates = { game: GameKey; dates: string[] };

export type PickRequest = { count: number } & (
  | { algorithm: "RANDOM" }
  | { algorithm: "SEEDED"; birthday: string }
  | { algorithm: "NAME_SEEDED"; name: string }
);

type PickSets = { game: GameKey; drawDate: string; sets: Numbers[] };

export type PickResponse = PickSets & { algorithm: PickRequest["algorithm"] };

export type Recommendation = PickSets & {
  strategy: {
    coldWeight: number;
    hotWeight: number;
    recentWindow: number;
    reason: string | null;
    reasonJa: string | null;
    reasonEn: string | null;
    model: string | null;
    fallback: boolean;
    createdAt: string;
    replayDraws: number | null;
    armHitRate: number | null;
    randomHitRate: number | null;
  };
};

export type ChatMessage = {
  id: string;
  nickname: string;
  text: string;
  sentAt: string;
};

export type ChatEvent =
  | { type: "HISTORY"; messages: ChatMessage[] }
  | ({ type: "MESSAGE" } & ChatMessage)
  | { type: "DELETED"; id: string }
  | ({ type: "ERROR" } & ApiError);

export type ChatSend = { type: "SEND"; nickname: string; text: string };
