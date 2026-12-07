import { chatLimits, drawStatsLimit, maxNameLength } from "../settings";
import en from "./en.json";
import ja from "./ja.json";
import ko from "./ko.json";

// 페이지마다 한 언어만 보인다 (U-10). 문구는 언어별 JSON에 두고, {key} 자리만 여기서 채운다.
export const langs = ["ko", "ja", "en"] as const;
export type Lang = (typeof langs)[number];
export const defaultLang: Lang = "ko";
export const isLang = (value: string): value is Lang => (langs as readonly string[]).includes(value);

// ja · en이 ko와 같은 모양인지 타입으로 확인한다.
const dictionaries: Record<Lang, typeof ko> = { ko, ja, en };
const percent: Record<Lang, Intl.NumberFormat> = {
  ko: new Intl.NumberFormat("ko", { style: "percent", minimumFractionDigits: 2 }),
  ja: new Intl.NumberFormat("ja", { style: "percent", minimumFractionDigits: 2 }),
  en: new Intl.NumberFormat("en", { style: "percent", minimumFractionDigits: 2 }),
};

const fill = (template: string, values: Record<string, string | number>) =>
  template.replace(/\{(\w+)\}/g, (_, key: string) => String(values[key]));

export function getMessages(lang: Lang) {
  const text = dictionaries[lang];
  return {
    ...text,
    lang,
    enterCountry: (country: string) => fill(text.enterCountry, { country }),
    countryReadySoon: (country: string) => fill(text.countryReadySoon, { country }),
    roundNumber: (drawNo: number) => fill(text.roundNumber, { drawNo }),
    stats: fill(text.stats, { limit: drawStatsLimit }),
    rank: (rank: number) => fill(text.rank, { rank }),
    ruleRange: (label: string, min: number, max: number, count: number) =>
      fill(text.ruleRange, { label, min, max, count }),
    name: fill(text.name, { max: maxNameLength }),
    setNumber: (index: number) => fill(text.setNumber, { index }),
    chatNickname: fill(text.chatNickname, { max: chatLimits.nickname }),
    chatMessage: fill(text.chatMessage, { max: chatLimits.message }),
    chatInvalid: fill(text.chatInvalid, chatLimits),
    aiReplay: (draws: number, hit: number, random: number) =>
      fill(text.aiReplay, { draws: draws.toLocaleString(lang), hit: percent[lang].format(hit), random: percent[lang].format(random) }),
    strategyValues: (cold: number, hot: number, window: number) => fill(text.strategyValues, { cold, hot, window }),
    seoCountryTitle: (country: string) => fill(text.seoCountryTitle, { country }),
    seoCountryDescription: (country: string) => fill(text.seoCountryDescription, { country }),
    seoGameTitle: (game: string) => fill(text.seoGameTitle, { game }),
    seoGameDescription: (game: string) => fill(text.seoGameDescription, { game }),
    drawHeading: (game: string, label: string) => fill(text.drawHeading, { game, label }),
    seoDrawDescription: (game: string, date: string, numbers: string) =>
      fill(text.seoDrawDescription, { game, date, numbers }),
    drawPageCta: (game: string) => fill(text.drawPageCta, { game }),
    gameName: (game: { game: keyof typeof text.games; name: string }) => text.games[game.game] ?? game.name,
    buyLinkLabel: ({ label, url }: { label: string; url: string }) =>
      (text.buyLinks as Record<string, string>)[new URL(url).host] ?? label,
  };
}

export type Messages = ReturnType<typeof getMessages>;
