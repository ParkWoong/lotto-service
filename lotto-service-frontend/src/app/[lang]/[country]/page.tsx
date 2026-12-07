import type { Metadata } from "next";
import CountryPage from "@/components/country-page";
import { serverMessages } from "@/messages/server";
import { alternates } from "@/seo";
import { isCountryKey } from "@/settings";

type Params = Promise<{ country: string }>;

export async function generateMetadata({ params }: { params: Params }): Promise<Metadata> {
  const [{ country }, messages] = await Promise.all([params, serverMessages()]);
  if (!isCountryKey(country)) {
    return {};
  }
  const name = messages.countries[country];
  return {
    title: messages.seoCountryTitle(name),
    description: messages.seoCountryDescription(name),
    alternates: alternates(messages.lang, `/${country}`),
  };
}

export default function CountryIndexPage({ params }: { params: Params }) {
  return <CountryPage params={params} />;
}
