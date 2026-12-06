import { notFound } from "next/navigation";
import { Suspense } from "react";
import type { Game, Recommendation } from "@/api-contract";
import { readBackend } from "@/backend";
import NumberSets from "@/components/number-sets";
import PickForm from "@/components/pick-form";
import { messages } from "@/messages";
import { apiPaths } from "@/settings";

type Params = Promise<{ country: string; game: string }>;

export default function GamePage({ params }: { params: Params }) {
  return (
    <Suspense fallback={<main className="shell page"><p className="state">{messages.loading}</p></main>}>
      <GameDetails params={params} />
    </Suspense>
  );
}

async function GameDetails({ params }: { params: Params }) {
  const { country, game: gameKey } = await params;
  const games = await readBackend<Game[]>(apiPaths.games).catch(() => null);
  if (!games) {
    return <main className="shell page"><p className="state">{messages.loadFailed}</p></main>;
  }

  const game = games.find((entry) => entry.country === country && entry.game === gameKey);
  if (!game) {
    notFound();
  }

  const { main, extra } = game.rule;
  return (
    <main className="shell page">
      <div className="page-head">
        <h1>{game.name}</h1>
        <p className="meta">{messages.nextDraw} <time dateTime={game.nextDrawAt}>{game.nextDrawDate}</time></p>
        {!game.ready && <p className="state">{messages.readySoon}</p>}
      </div>
      <div className="game-layout">
      <div className="game-main">
      <PickForm key={game.game} endpoint={apiPaths.picks(game)} timezone={game.timezone} />
      <section className="panel">
        <h2>{messages.ai}</h2>
        <Suspense fallback={<p className="state">{messages.loading}</p>}>
          <Recommendations game={game} />
        </Suspense>
      </section>
      </div>
      <aside className="game-side">
      <section className="side-block">
        <h2>{messages.rules}</h2>
        <p>{messages.ruleRange(messages.mainNumbers, main.min, main.max, main.count)}</p>
        {extra.count > 0 && (
          <>
            <p>{messages.ruleRange(
              extra.pool === "SAME" ? messages.bonusNumbers : messages.extraNumbers,
              extra.min,
              extra.max,
              extra.count,
            )}</p>
            {extra.pool === "SAME" && <p>{messages.samePool}</p>}
          </>
        )}
      </section>
      <section className="side-block">
        <h2>{messages.buy}</h2>
        <ul className="notice">{messages.buyNotice.map((line) => <li key={line}>{line}</li>)}</ul>
        <ul className="links">
          {game.buyLinks.map(({ label, url }) => (
            <li key={url}><a href={url} target="_blank" rel="noopener noreferrer">{label}</a></li>
          ))}
        </ul>
      </section>
      <p className="source">{messages.sources[game.country]}</p>
      </aside>
      </div>
    </main>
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
