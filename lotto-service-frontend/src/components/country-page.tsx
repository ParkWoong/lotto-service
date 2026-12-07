import Link from "next/link";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import type { Game, Recommendation } from "@/api-contract";
import { readBackend } from "@/backend";
import { messages } from "@/messages";
import { apiPaths, hasSource, isCountryKey, routes, type CountryKey } from "@/settings";
import ChatPanel from "./chat-panel";
import GameResults from "./game-results";
import NumberSets from "./number-sets";
import PickForm from "./pick-form";
import WorldArt from "./world-art";

type Params = Promise<{ country: string; game?: string }>;

// 나라 페이지 (design-ref 와이어프레임): 위 = 내 번호 만들기 · AI 추천, 아래 = 로또별 결과, 옆 = 따라 내려오는 채팅.
export default function CountryPage({ params }: { params: Params }) {
  return (
    <Suspense fallback={<main className="shell page"><p className="state">{messages.loading}</p></main>}>
      <CountryDetails params={params} />
    </Suspense>
  );
}

async function CountryDetails({ params }: { params: Params }) {
  const { country, game: gameKey } = await params;
  if (!isCountryKey(country)) {
    notFound();
  }

  const games = await readBackend<Game[]>(apiPaths.games).catch(() => null);
  if (!games) {
    return <World country={country}><p className="state">{messages.loadFailed}</p></World>;
  }

  const countryGames = games.filter((entry) => entry.country === country);
  if (countryGames.length === 0) {
    return <World country={country}><p className="panel state">{messages.countryReadySoon(messages.countries[country])}</p></World>;
  }

  const game = gameKey ? countryGames.find((entry) => entry.game === gameKey) : countryGames[0];
  if (!game) {
    notFound();
  }

  return (
    <World country={country}>
      <div className="country-layout">
        <div className="country-main">
          {countryGames.length > 1 && (
            <nav className="game-switch" aria-label={messages.game}>
              {countryGames.map((entry) => (
                <Link key={entry.game} href={routes.game(entry)} aria-current={entry.game === game.game ? "page" : undefined}>
                  {entry.name}
                </Link>
              ))}
            </nav>
          )}
          <div className="workbench">
            <PickForm key={game.game} endpoint={apiPaths.picks(game)} timezone={game.timezone} />
            <section className="panel" aria-labelledby="ai-heading">
              <h2 id="ai-heading">{messages.ai}</h2>
              <p className="meta">{game.name}</p>
              <Suspense fallback={<p className="state">{messages.loading}</p>}>
                <Recommendations game={game} />
              </Suspense>
            </section>
          </div>
          <section className="results" aria-labelledby="results-heading">
            <h2 id="results-heading">{messages.results}</h2>
            {countryGames.map((entry) => <GameResults key={entry.game} game={entry} />)}
          </section>
          <GameInfo game={game} />
        </div>
        <aside className="country-side">
          <ChatPanel />
        </aside>
      </div>
    </World>
  );
}

function World({ country, children }: { country: CountryKey; children: React.ReactNode }) {
  return (
    <main className="world" data-country={country}>
      <div className="world-hero">
        <div className="shell world-hero-inner">
          <div>
            <p className="world-kicker">{messages.worlds[country]}</p>
            <h1>{messages.countries[country]}</h1>
          </div>
          <WorldArt country={country} />
        </div>
      </div>
      <div className="shell page">{children}</div>
    </main>
  );
}

function GameInfo({ game }: { game: Game }) {
  const { main, extra } = game.rule;
  return (
    <section className="panel info" aria-label={`${game.name} ${messages.rules} · ${messages.buy}`}>
      <div>
        <h3>{messages.rules}</h3>
        <p>{messages.ruleRange(messages.mainNumbers, main.min, main.max, main.count)}</p>
        {extra.count > 0 && (
          <>
            <p>{messages.ruleRange(
              extra.pool === "SAME" ? messages.bonusNumbers : messages.extraNumbers,
              extra.min,
              extra.max,
              extra.count,
            )}</p>
            {extra.pool === "SAME" && <p className="meta">{messages.samePool}</p>}
          </>
        )}
      </div>
      <div>
        <h3>{messages.buy}</h3>
        <ul className="notice">{messages.buyNotice.map((line) => <li key={line}>{line}</li>)}</ul>
        <ul className="links">
          {game.buyLinks.map(({ label, url }) => (
            <li key={url}><a href={url} target="_blank" rel="noopener noreferrer">{label}</a></li>
          ))}
        </ul>
        {hasSource(game.country) && <p className="source">{messages.sources[game.country]}</p>}
      </div>
    </section>
  );
}

async function Recommendations({ game }: { game: Game }) {
  const recommendation = await readBackend<Recommendation>(apiPaths.recommendations(game)).catch(() => undefined);
  if (!recommendation) {
    return <p className="state">{recommendation === null ? messages.readySoon : messages.loadFailed}</p>;
  }

  const { drawDate, sets, strategy } = recommendation;
  return (
    <>
      <p className="meta">{messages.targetDraw} <time dateTime={drawDate}>{drawDate}</time></p>
      <NumberSets sets={sets} />
      <div className="reason">
        <h3>{messages.aiReason}</h3>
        <p>{strategy.reason}</p>
        <p className="meta">
          {messages.model} {strategy.model ?? messages.notApplicable}
          {strategy.fallback && ` (${messages.fallback})`}
        </p>
      </div>
    </>
  );
}
