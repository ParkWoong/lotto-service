import Link from "next/link";
import { Suspense } from "react";
import type { DrawStats, Game, LatestDraw } from "@/api-contract";
import { readBackend } from "@/backend";
import { serverMessages } from "@/messages/server";
import { apiPaths, rankColumns, routes } from "@/settings";
import GameEmblem from "./game-emblem";
import NumberChips from "./number-chips";

// 와이어프레임 "로또별 결과": 로고 · 최신 당첨 번호 · 최근 회차별 1~5등 카운트.
export default async function GameResults({ game }: { game: Game }) {
  const messages = await serverMessages();
  const name = messages.gameName(game);
  return (
    <section className="panel result" aria-labelledby={`result-${game.game}`}>
      <div className="result-head">
        <GameEmblem name={name} game={game} />
        <div>
          <h3 id={`result-${game.game}`}><Link href={routes.game(messages.lang, game)}>{name}</Link></h3>
          <p className="meta">{messages.nextDraw} <time dateTime={game.nextDrawAt}>{game.nextDrawDate}</time></p>
        </div>
      </div>
      {game.ready ? (
        <Suspense fallback={<p className="state">{messages.loading}</p>}>
          <ResultBody game={game} />
        </Suspense>
      ) : <p className="state">{messages.readySoon}</p>}
      <p className="source">{messages.sources[game.country]}</p>
    </section>
  );
}

async function ResultBody({ game }: { game: Game }) {
  const messages = await serverMessages();
  const [latest, stats] = await Promise.all([
    readBackend<LatestDraw>(apiPaths.latest(game)).catch(() => undefined),
    readBackend<DrawStats>(apiPaths.drawStats(game)).catch(() => undefined),
  ]);

  return (
    <>
      <div className="latest">
        <h4>{messages.latest}</h4>
        {latest ? (
          <>
            <p className="meta">
              <Link href={routes.draw(messages.lang, game, latest.drawDate)}>
                <time dateTime={latest.drawDate}>{latest.drawDate}</time>
              </Link>
              {latest.drawNo !== null && ` (${messages.roundNumber(latest.drawNo)})`}
            </p>
            <p>
              <NumberChips
                main={latest.main}
                extra={latest.extra}
                mainLabel={messages.mainNumbers}
                extraLabel={game.rule.extra.pool === "SAME" ? messages.bonusNumbers : messages.extraNumbers}
              />
            </p>
          </>
        ) : <p className="state">{latest === null ? messages.readySoon : messages.loadFailed}</p>}
      </div>
      {!stats && <p className="state">{messages.loadFailed}</p>}
      {stats && (
        <div className="ranks table-wrap">
          <table className="stats">
            <caption>{messages.gameName(game)} {messages.stats}</caption>
            <thead>
              <tr>
                <th scope="col">{messages.drawDate}</th>
                {rankColumns.map((rank) => <th key={rank} scope="col">{messages.rank(rank)}</th>)}
              </tr>
            </thead>
            <tbody>
              {stats.rows.map((row) => (
                <tr key={row.drawDate}>
                  <th scope="row"><time dateTime={row.drawDate}>{row.drawDate}</time></th>
                  {rankColumns.map((rank) => <td key={rank}>{row.ranks[rank - 1]}</td>)}
                </tr>
              ))}
              {stats.rows.length === 0 && (
                <tr><td className="empty" colSpan={rankColumns.length + 1}>{messages.noStats}</td></tr>
              )}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}
