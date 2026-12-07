import Link from "next/link";
import { Suspense } from "react";
import type { Game, LatestDraw } from "@/api-contract";
import { readBackend } from "@/backend";
import GameEmblem from "@/components/game-emblem";
import NumberChips from "@/components/number-chips";
import { GameSky } from "@/components/country-page";
import NumberSky from "@/components/number-sky";
import { messages } from "@/messages";
import { apiPaths, countries, emptySkySize, routes, type CountryKey } from "@/settings";

// 메인: 나라별 카드 (위: 첫 게임 최신 번호 별자리). 각 카드에 그 나라 게임의 최신 당첨 번호를 싣고, 자세한 건 나라 페이지로 보낸다.
export default function HomePage() {
  return (
    <main className="home">
      <div className="shell home-hero">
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
  const games = await readBackend<Game[]>(apiPaths.games).catch(() => null);
  return (
    <div className="planets">
      {countries.map((country) => (
        <CountryCard key={country} country={country} games={games?.filter((game) => game.country === country)} />
      ))}
    </div>
  );
}

function CountryCard({ country, games }: { country: CountryKey; games?: Game[] }) {
  const name = messages.countries[country];
  return (
    <section className="panel planet" data-country={country} aria-labelledby={`planet-${country}`}>
      {games?.[0]?.ready ? (
        <Suspense fallback={<NumberSky max={games[0].rule.main.max} />}>
          <GameSky game={games[0]} />
        </Suspense>
      ) : <NumberSky max={games?.[0]?.rule.main.max ?? emptySkySize} />}
      <div className="planet-head">
        <h2 id={`planet-${country}`}><Link href={routes.country(country)}>{name}</Link></h2>
      </div>
      {!games && <p className="state">{messages.loadFailed}</p>}
      {games?.length === 0 && <p className="state">{messages.readySoon}</p>}
      {games && games.length > 0 && (
        <ul className="planet-games" aria-label={messages.gamesHere}>
          {games.map((game) => (
            <li key={game.game}>
              <GameEmblem game={game} />
              <div>
                <h3><Link href={routes.game(game)}>{game.name}</Link></h3>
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
      <Link className="button planet-enter" href={routes.country(country)}>{messages.enterCountry(name)}</Link>
    </section>
  );
}

async function Latest({ game }: { game: Game }) {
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
        extraLabel={game.rule.extra.pool === "SAME" ? messages.bonusNumbers : messages.extraNumbers}
      />
    </p>
  );
}
