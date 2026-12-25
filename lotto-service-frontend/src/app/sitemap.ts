import type { MetadataRoute } from "next";
import type { DrawDates, Game } from "@/api-contract";
import { readBackend } from "@/backend";
import { langs } from "@/messages";
import { apiPaths, countries, siteUrl } from "@/settings";

// 언어마다 한 줄씩, 같은 페이지의 다른 언어를 alternates로 묶는다. 회차는 약 9천 × 3 (한 파일 한도 5만 안).
function entries(rest: string, lastModified?: string): MetadataRoute.Sitemap {
  const languages = Object.fromEntries(langs.map((lang) => [lang, `${siteUrl}/${lang}${rest}`]));
  return langs.map((lang) => ({
    url: `${siteUrl}/${lang}${rest}`,
    ...(lastModified && { lastModified }),
    alternates: { languages },
  }));
}

export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
  const games = (await readBackend<Game[]>(apiPaths.games).catch(() => null)) ?? [];
  const dates = await Promise.all(
    games.map((game) => readBackend<DrawDates>(apiPaths.drawDates(game)).catch(() => null)),
  );
  return [
    ...entries(""),
    ...entries("/privacy"),
    ...countries.flatMap((country) => entries(`/${country}`)),
    ...games.flatMap((game, index) => [
      ...entries(`/${game.country}/${game.game}`, dates[index]?.dates[0]),
      ...(dates[index]?.dates ?? []).flatMap((date) => entries(`/${game.country}/${game.game}/draws/${date}`, date)),
    ]),
  ];
}
