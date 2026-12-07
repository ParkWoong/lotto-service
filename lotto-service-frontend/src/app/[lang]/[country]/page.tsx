import CountryPage from "@/components/country-page";

export default function CountryIndexPage({ params }: { params: Promise<{ country: string }> }) {
  return <CountryPage params={params} />;
}
