import Link from "next/link";
import { Suspense } from "react";
import type { DrawStats, Game, LatestDraw } from "@/api-contract";
import { readBackend } from "@/backend";
import { messages } from "@/messages";
import { apiPaths, hasSource, rankColumns, routes } from "@/settings";
import GameEmblem from "./game-emblem";
import NumberChips from "./number-chips";

// 와이어프레임 "로또별 결과": 로고 · 최신 당첨 번호 · 최근 회차 1~5등 카운트, 지난 기록은 접어 둔다.
export default function GameResults({ game }: { game: Game }) {
  return (
    <section className="panel result" aria-labelledby={`result-${game.game}`}>
      <div className="result-head">
        <GameEmblem game={game} />
        <div>
          <h3 id={`result-${game.game}`}><Link href={routes.game(game)}>{game.name}</Link></h3>
          <p className="meta">{messages.nextDraw} <time dateTime={game.nextDrawAt}>{game.nextDrawDate}</time></p>
        </div>
      </div>
      {game.ready ? (
        <Suspense fallback={<p className="state">{messages.loading}</p>}>
          <ResultBody game={game} />
        </Suspense>
      ) : <p className="state">{messages.readySoon}</p>}
      {hasSource(game.country) && <p className="source">{messages.sources[game.country]}</p>}
    </section>
  );
}

async function ResultBody({ game }: { game: Game }) {
  const [latest, stats] = await Promise.all([
    readBackend<LatestDraw>(apiPaths.latest(game)).catch(() => undefined),
    readBackend<DrawStats>(apiPaths.drawStats(game)).catch(() => undefined),
  ]);
  const recent = stats?.rows[0];

  return (
    <>
      <div className="latest">
        <h4>{messages.latest}</h4>
        {latest ? (
          <>
            <p className="meta">
              <time dateTime={latest.drawDate}>{latest.drawDate}</time>
              {game.country === "japan" && latest.drawNo !== null && ` (${messages.roundNumber(latest.drawNo)})`}
            </p>
            <p>
              <NumberChips
                main={latest.main}
                extra={latest.extra}
                extraLabel={game.rule.extra.pool === "SAME" ? messages.bonusNumbers : messages.extraNumbers}
              />
            </p>
          </>
        ) : <p className="state">{latest === null ? messages.readySoon : messages.loadFailed}</p>}
      </div>
      {!stats && <p className="state">{messages.loadFailed}</p>}
      {stats && (
        <>
          <div className="ranks">
            <h4>{messages.latestRanks}</h4>
            {recent ? (
              <dl>
                {rankColumns.map((rank) => (
                  <div key={rank}><dt>{messages.rank(rank)}</dt><dd>{recent.ranks[rank - 1]}</dd></div>
                ))}
              </dl>
            ) : <p className="state">{messages.noStats}</p>}
          </div>
          <details className="history">
            <summary>{messages.showStats}</summary>
            <div className="table-wrap">
              <table className="stats">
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
                    <tr><td className="empty" colSpan={rankColumns.length + 4}>{messages.noStats}</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </details>
        </>
      )}
    </>
  );
}
