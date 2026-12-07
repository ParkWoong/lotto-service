"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useMessages } from "@/messages/client";
import { countries, countryLang, routes } from "@/settings";

export default function CountryTabs() {
  const messages = useMessages();
  const current = usePathname().split("/")[2];
  return (
    <nav className="country-tabs" aria-label={messages.countriesNav}>
      {countries.map((country) => (
        <Link
          key={country}
          href={routes.country(countryLang[country], country)}
          data-country={country}
          aria-current={current === country ? "page" : undefined}
        >
          {messages.countries[country]}
        </Link>
      ))}
    </nav>
  );
}
