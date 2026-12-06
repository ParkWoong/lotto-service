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
    <Suspense fallback={<main><p>{messages.loading}</p></main>}>
      <GameDetails params={params} />
    </Suspense>
  );
}

async function GameDetails({ params }: { params: Params }) {
  const { country, game: gameKey } = await params;
  const games = await readBackend<Game[]>(apiPaths.games).catch(() => null);
  if (!games) {
    return <main><p>{messages.loadFailed}</p></main>;
  }

  const game = games.find((entry) => entry.country === country && entry.game === gameKey);
  if (!game) {
    notFound();
  }

  const { main, extra } = game.rule;
  return (
    <main>
      <h1>{game.name}</h1>
      <p>{messages.nextDraw} <time dateTime={game.nextDrawAt}>{game.nextDrawDate}</time></p>
      {!game.ready && <p>{messages.readySoon}</p>}
      <section>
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
      <PickForm key={game.game} endpoint={apiPaths.picks(game)} timezone={game.timezone} />
      <section>
        <h2>{messages.ai}</h2>
        <Suspense fallback={<p>{messages.loading}</p>}>
          <Recommendations game={game} />
        </Suspense>
      </section>
      <section>
        <h2>{messages.buy}</h2>
        <p>{messages.buyNotice}</p>
        <ul>
          {game.buyLinks.map(({ label, url }) => (
            <li key={url}><a href={url} target="_blank" rel="noopener noreferrer">{label}</a></li>
          ))}
        </ul>
      </section>
      <p>{messages.sources[game.country]}</p>
    </main>
  );
}

async function Recommendations({ game }: { game: Game }) {
  const recommendation = await readBackend<Recommendation>(apiPaths.recommendations(game)).catch(() => undefined);
  if (!recommendation) {
    return <p>{recommendation === null ? messages.readySoon : messages.loadFailed}</p>;
  }

  const { drawDate, sets, strategy } = recommendation;
  return (
    <>
      <p>{messages.targetDraw} <time dateTime={drawDate}>{drawDate}</time></p>
      <NumberSets sets={sets} />
      <h3>{messages.aiReason}</h3>
      <p>{strategy.reason}</p>
      <p>
        {messages.model} {strategy.model ?? messages.notApplicable}
        {strategy.fallback && ` · ${messages.fallback}`}
      </p>
    </>
  );
}
