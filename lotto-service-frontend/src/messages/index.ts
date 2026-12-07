import { chatLimits, drawStatsLimit, maxNameLength } from "../settings";
import ko from "./ko.json";

// 문구는 언어별 JSON(ko.json)에 두고, {key} 자리만 여기서 채운다.
const fill = (template: string, values: Record<string, string | number>) =>
  template.replace(/\{(\w+)\}/g, (_, key: string) => String(values[key]));

export const messages = {
  ...ko,
  enterCountry: (country: string) => fill(ko.enterCountry, { country }),
  countryReadySoon: (country: string) => fill(ko.countryReadySoon, { country }),
  roundNumber: (drawNo: number) => fill(ko.roundNumber, { drawNo }),
  stats: fill(ko.stats, { limit: drawStatsLimit }),
  showStats: fill(ko.showStats, { limit: drawStatsLimit }),
  rank: (rank: number) => fill(ko.rank, { rank }),
  ruleRange: (label: string, min: number, max: number, count: number) =>
    fill(ko.ruleRange, { label, min, max, count }),
  name: fill(ko.name, { max: maxNameLength }),
  setNumber: (index: number) => fill(ko.setNumber, { index }),
  chatNickname: fill(ko.chatNickname, { max: chatLimits.nickname }),
  chatMessage: fill(ko.chatMessage, { max: chatLimits.message }),
  chatInvalid: fill(ko.chatInvalid, chatLimits),
};
