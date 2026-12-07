import Link from "next/link";
import { Suspense } from "react";
import type { Game, LatestDraw } from "@/api-contract";
import { readBackend } from "@/backend";
import GameEmblem from "@/components/game-emblem";
import NumberChips from "@/components/number-chips";
import DrawMachine from "@/components/draw-machine";
import type { Metadata } from "next";
import { serverMessages } from "@/messages/server";
import { alternates } from "@/seo";
import type { Messages } from "@/messages";
import { apiPaths, countries, countryLang, routes, type CountryKey } from "@/settings";

// 메인: 가운데 서비스 이름 + 추첨기 그림, 아래 나라별 카드. 각 카드에 그 나라 게임의 최신 당첨 번호를 싣고, 자세한 건 나라 페이지로 보낸다.
export async function generateMetadata(): Promise<Metadata> {
  const messages = await serverMessages();
  return { alternates: alternates(messages.lang, "") };
}

export default async function HomePage() {
  const messages = await serverMessages();
  return (
    <main className="home">
      <div className="shell home-hero">
        <DrawMachine />
        <h1>{messages.title}</h1>
        <p className="lead">{messages.tagline}</p>
      </div>
      <div className="shell page">
        <Suspense fallback={<p className="state">{messages.loading}</p>}>
          <Countries />
        </Suspense>
      </div>
    </main>
  );
}

async function Countries() {
  const messages = await serverMessages();
  const games = await readBackend<Game[]>(apiPaths.games).catch(() => null);
  return (
    <div className="country-cards">
      {countries.map((country) => (
        <CountryCard key={country} messages={messages} country={country} games={games?.filter((game) => game.country === country)} />
      ))}
    </div>
  );
}

function CountryCard({ messages, country, games }: { messages: Messages; country: CountryKey; games?: Game[] }) {
  const name = messages.countries[country];
  const lang = countryLang[country];
  return (
    <section className="panel country-card" data-country={country} aria-labelledby={`card-${country}`}>
      <div className="country-card-head">
        <h2 id={`card-${country}`}><Link href={routes.country(lang, country)}>{name}</Link></h2>
        <Link className="button button-small" href={routes.country(lang, country)}>{messages.enterCountry(name)}</Link>
      </div>
      {!games && <p className="state">{messages.loadFailed}</p>}
      {games?.length === 0 && <p className="state">{messages.readySoon}</p>}
      {games && games.length > 0 && (
        <ul className="country-games" aria-label={messages.gamesHere}>
          {games.map((game) => (
            <li key={game.game}>
              <GameEmblem name={messages.gameName(game)} game={game} />
              <div>
                <h3><Link href={routes.game(lang, game)}>{messages.gameName(game)}</Link></h3>
                {game.ready ? (
                  <Suspense fallback={<p className="state">{messages.loading}</p>}>
                    <Latest game={game} />
                  </Suspense>
                ) : <p className="state">{messages.readySoon}</p>}
                <p className="meta">{messages.nextDraw} <time dateTime={game.nextDrawAt}>{game.nextDrawDate}</time></p>
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

async function Latest({ game }: { game: Game }) {
  const messages = await serverMessages();
  const latest = await readBackend<LatestDraw>(apiPaths.latest(game)).catch(() => undefined);
  if (!latest) {
    return <p className="state">{latest === null ? messages.readySoon : messages.loadFailed}</p>;
  }
  return (
    <p>
      <span className="meta"><time dateTime={latest.drawDate}>{latest.drawDate}</time></span>{" "}
      <NumberChips
        main={latest.main}
        extra={latest.extra}
        mainLabel={messages.mainNumbers}
        extraLabel={game.rule.extra.pool === "SAME" ? messages.bonusNumbers : messages.extraNumbers}
      />
    </p>
  );
}
