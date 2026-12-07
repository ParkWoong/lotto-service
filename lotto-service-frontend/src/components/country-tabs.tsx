"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { messages } from "@/messages";
import { countries, routes } from "@/settings";

export default function CountryTabs() {
  const current = usePathname().split("/")[1];
  return (
    <nav className="country-tabs" aria-label={messages.countriesNav}>
      {countries.map((country) => (
        <Link
          key={country}
          href={routes.country(country)}
          data-country={country}
          aria-current={current === country ? "page" : undefined}
        >
          {messages.countries[country]}
        </Link>
      ))}
    </nav>
  );
}
