import type { Metadata } from "next";
import CountryPage from "@/components/country-page";
import { serverMessages } from "@/messages/server";
import { alternates } from "@/seo";
import { isCountryKey } from "@/settings";

type Params = Promise<{ country: string; game: string }>;

export async function generateMetadata({ params }: { params: Params }): Promise<Metadata> {
  const [{ country, game }, messages] = await Promise.all([params, serverMessages()]);
  if (!isCountryKey(country) || !(game in messages.games)) {
    return {};
  }
  const name = messages.games[game as keyof typeof messages.games];
  return {
    title: messages.seoGameTitle(name),
    description: messages.seoGameDescription(name),
    alternates: alternates(messages.lang, `/${country}/${game}`),
  };
}

export default function GamePage({ params }: { params: Params }) {
  return <CountryPage params={params} />;
}
