import Link from "next/link";
import { Suspense } from "react";
import type { DrawStats, Game, LatestDraw } from "@/api-contract";
import { readBackend } from "@/backend";
import { messages } from "@/messages";
import { apiPaths, rankColumns, routes } from "@/settings";

export default function HomePage() {
  return (
    <main>
      <h1>{messages.title}</h1>
      <Suspense fallback={<p>{messages.loading}</p>}>
        <Games />
      </Suspense>
    </main>
  );
}

async function Games() {
  const games = await readBackend<Game[]>(apiPaths.games).catch(() => null);
  if (!games) {
    return <p>{messages.loadFailed}</p>;
  }

  return games.map((game) => (
    <section key={game.game}>
      <h2><Link href={routes.game(game)}>{game.name}</Link></h2>
      <p>{messages.nextDraw} <time dateTime={game.nextDrawAt}>{game.nextDrawDate}</time></p>
      {game.ready ? (
        <Suspense fallback={<p>{messages.loading}</p>}>
          <GameResults game={game} />
        </Suspense>
      ) : <p>{messages.readySoon}</p>}
      <p>{messages.sources[game.country]}</p>
    </section>
  ));
}

async function GameResults({ game }: { game: Game }) {
  const [latest, stats] = await Promise.all([
    readBackend<LatestDraw>(apiPaths.latest(game)).catch(() => undefined),
    readBackend<DrawStats>(apiPaths.drawStats(game)).catch(() => undefined),
  ]);

  return (
    <>
      <h3>{messages.latest}</h3>
      {latest ? (
        <p>
          <time dateTime={latest.drawDate}>{latest.drawDate}</time>
          {game.country === "japan" && latest.drawNo !== null && ` (${messages.roundNumber(latest.drawNo)})`}
          {" · "}{messages.mainNumbers} {latest.main.join(", ")}
          {latest.extra.length > 0 && (
            <>{" · "}{game.rule.extra.pool === "SAME" ? messages.bonusNumbers : messages.extraNumbers} {latest.extra.join(", ")}</>
          )}
        </p>
      ) : <p>{latest === null ? messages.readySoon : messages.loadFailed}</p>}
      {stats ? (
        <table>
          <caption>{game.name} {messages.stats}</caption>
          <thead>
            <tr>
              <th scope="col">{messages.drawDate}</th>
              <th scope="col">{messages.round}</th>
              <th scope="col">{messages.totalPicks}</th>
              {rankColumns.map((rank) => <th key={rank} scope="col">{messages.rank(rank)}</th>)}
              <th scope="col">{messages.rank6Plus}</th>
            </tr>
          </thead>
          <tbody>
            {stats.rows.map((row) => (
              <tr key={row.drawDate}>
                <th scope="row"><time dateTime={row.drawDate}>{row.drawDate}</time></th>
                <td>{row.drawNo ?? messages.notApplicable}</td>
                <td>{row.totalPicks}</td>
                {rankColumns.map((rank) => <td key={rank}>{row.ranks[rank - 1]}</td>)}
                <td>{row.rank6Plus ?? messages.notApplicable}</td>
              </tr>
            ))}
            {stats.rows.length === 0 && (
              <tr><td colSpan={rankColumns.length + 4}>{messages.noStats}</td></tr>
            )}
          </tbody>
        </table>
      ) : <p>{messages.loadFailed}</p>}
    </>
  );
}
