import Link from "next/link";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import type { Game, Recommendation } from "@/api-contract";
import { readBackend } from "@/backend";
import type { Messages } from "@/messages";
import { serverMessages } from "@/messages/server";
import { apiPaths, countryLang, isCountryKey, routes, type CountryKey } from "@/settings";
import DrawMachine from "./draw-machine";
import GameResults from "./game-results";
import NumberSets from "./number-sets";
import PickForm from "./pick-form";

type Params = Promise<{ country: string; game?: string }>;

// 나라 페이지 (design-ref 와이어프레임, U-07 순서): 게임 탭 → 로또별 결과 → 내 번호 만들기 | AI 추천 → 규칙 · 구매. 채팅은 트래픽이 늘면 다시 붙인다.
export default async function CountryPage({ params }: { params: Params }) {
  const messages = await serverMessages();
  return (
    <Suspense fallback={<main className="shell page"><p className="state">{messages.loading}</p></main>}>
      <CountryDetails params={params} />
    </Suspense>
  );
}

async function CountryDetails({ params }: { params: Params }) {
  const messages = await serverMessages();
  const { country, game: gameKey } = await params;
  if (!isCountryKey(country)) {
    notFound();
  }

  const games = await readBackend<Game[]>(apiPaths.games).catch(() => null);
  if (!games) {
    return <World messages={messages} country={country}><p className="state">{messages.loadFailed}</p></World>;
  }

  const countryGames = games.filter((entry) => entry.country === country);
  if (countryGames.length === 0) {
    return <World messages={messages} country={country}><p className="panel state">{messages.countryReadySoon(messages.countries[country])}</p></World>;
  }

  const game = gameKey ? countryGames.find((entry) => entry.game === gameKey) : countryGames[0];
  if (!game) {
    notFound();
  }

  return (
    <World messages={messages} country={country} games={countryGames}>
      {countryGames.length > 1 && (
        // 게임 선택은 화면 언어와 관계없이 그 나라 말로 보여준다 (백엔드 name이 원어).
        <nav className="game-switch" aria-label={messages.game} lang={countryLang[country]}>
          {countryGames.map((entry) => (
            <Link key={entry.game} href={routes.game(messages.lang, entry)} aria-current={entry.game === game.game ? "page" : undefined}>
              {entry.name}
            </Link>
          ))}
        </nav>
      )}
      <section className="results" aria-labelledby="results-heading">
        <h2 id="results-heading" className="visually-hidden">{messages.results}</h2>
        <GameResults game={game} />
      </section>
      <div className="workbench">
        <PickForm key={game.game} endpoint={apiPaths.picks(game)} timezone={game.timezone} extraLabel={extraLabel(messages, game)} />
        <section className="panel" aria-labelledby="ai-heading">
          <h2 id="ai-heading">{messages.ai}</h2>
          <Suspense fallback={<p className="state">{messages.loading}</p>}>
            <Recommendations game={game} />
          </Suspense>
        </section>
      </div>
      <GameInfo messages={messages} game={game} />
    </World>
  );
}

function World({ messages, country, games = [], children }: {
  messages: Messages;
  country: CountryKey;
  games?: Game[];
  children: React.ReactNode;
}) {
  return (
    <main className="world" data-country={country}>
      <div className="world-hero">
        <div className="shell world-hero-inner">
          <div className="world-hero-text">
            <p className="brand-title">{messages.title}</p>
            <h1>{messages.countries[country]}</h1>
            {games.length > 0 && <p className="world-kicker">{games.map((entry) => messages.gameName(entry)).join(" · ")}</p>}
          </div>
          <DrawMachine />
        </div>
      </div>
      <div className="shell page">{children}</div>
    </main>
  );
}

function GameInfo({ messages, game }: { messages: Messages; game: Game }) {
  const { main, extra } = game.rule;
  return (
    <section className="panel info" aria-label={`${messages.gameName(game)} ${messages.rules} · ${messages.buy}`}>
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
          {game.buyLinks.map((link) => (
            <li key={link.url}><a href={link.url} target="_blank" rel="noopener noreferrer">{messages.buyLinkLabel(link)}</a></li>
          ))}
        </ul>
        <p className="source">{messages.sources[game.country]}</p>
      </div>
    </section>
  );
}

async function Recommendations({ game }: { game: Game }) {
  const messages = await serverMessages();
  const recommendation = await readBackend<Recommendation>(apiPaths.recommendations(game)).catch(() => undefined);
  if (!recommendation) {
    return <p className="state">{recommendation === null ? messages.readySoon : messages.loadFailed}</p>;
  }

  const { drawDate, sets, strategy } = recommendation;
  return (
    <>
      <p className="meta">{messages.targetDraw} <time dateTime={drawDate}>{drawDate}</time></p>
      <NumberSets sets={sets} extraLabel={extraLabel(messages, game)} />
      <div className="reason">
        <h3>{messages.aiReason}</h3>
        <p>{reason(messages, strategy)}</p>
      </div>
    </>
  );
}

const extraLabel = (messages: Messages, game: Game) =>
  game.rule.extra.pool === "SAME" ? messages.bonusNumbers : messages.extraNumbers;

function reason(messages: Messages, strategy: Recommendation["strategy"]) {
  if (messages.lang === "ko") {
    return strategy.reason;
  }
  const translated = messages.lang === "ja" ? strategy.reasonJa : strategy.reasonEn;
  if (translated?.trim()) {
    return translated;
  }
  const { replayDraws, armHitRate, randomHitRate } = strategy;
  if (replayDraws != null && armHitRate != null && randomHitRate != null) {
    return messages.aiReplay(replayDraws, armHitRate, randomHitRate);
  }
  return messages.strategyValues(strategy.coldWeight, strategy.hotWeight, strategy.recentWindow);
}
