import CountryPage from "@/components/country-page";

export default function GamePage({ params }: { params: Promise<{ country: string; game: string }> }) {
  return <CountryPage params={params} />;
}
