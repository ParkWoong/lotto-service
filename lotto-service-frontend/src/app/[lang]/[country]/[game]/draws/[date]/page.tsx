import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import type { DrawDetail, Game } from "@/api-contract";
import { readBackend } from "@/backend";
import GameEmblem from "@/components/game-emblem";
import NumberChips from "@/components/number-chips";
import type { Messages } from "@/messages";
import { serverMessages } from "@/messages/server";
import { alternates } from "@/seo";
import { apiPaths, isCountryKey, routes } from "@/settings";

// 회차 하나의 당첨 번호 페이지 (T-019). "로또 1253회 당첨번호" 같은 검색으로 들어오는 입구.
type Params = Promise<{ country: string; game: string; date: string }>;

const isDate = (value: string) => /^\d{4}-\d{2}-\d{2}$/.test(value);

async function load(params: Params) {
  const { country, game: gameKey, date } = await params;
  if (!isCountryKey(country) || !isDate(date)) {
    return null;
  }
  const games = await readBackend<Game[]>(apiPaths.games);
  const game = games?.find((entry) => entry.country === country && entry.game === gameKey);
  if (!game) {
    return null;
  }
  const draw = await readBackend<DrawDetail>(apiPaths.draw(game, date));
  return draw ? { game, draw } : null;
}

const label = (messages: Messages, draw: DrawDetail) =>
  draw.drawNo === null ? draw.drawDate : messages.roundNumber(draw.drawNo);

const numbersText = (draw: DrawDetail) =>
  [draw.main.join(", "), draw.extra.join(", ")].filter(Boolean).join(" + ");

export async function generateMetadata({ params }: { params: Params }): Promise<Metadata> {
  const [found, messages] = await Promise.all([load(params).catch(() => null), serverMessages()]);
  if (!found) {
    return {};
  }
  const { game, draw } = found;
  const name = messages.gameName(game);
  const heading = messages.drawHeading(name, label(messages, draw));
  return {
    title: draw.drawNo === null ? heading : `${heading} (${draw.drawDate})`,
    description: messages.seoDrawDescription(name, draw.drawDate, numbersText(draw)),
    alternates: alternates(messages.lang, `/${game.country}/${game.game}/draws/${draw.drawDate}`),
  };
}

export default async function DrawPage({ params }: { params: Params }) {
  const messages = await serverMessages();
  return (
    <Suspense fallback={<main className="shell page"><p className="state">{messages.loading}</p></main>}>
      <DrawDetails params={params} />
    </Suspense>
  );
}

async function DrawDetails({ params }: { params: Params }) {
  const [found, messages] = await Promise.all([load(params), serverMessages()]);
  if (!found) {
    notFound();
  }
  const { game, draw } = found;
  const name = messages.gameName(game);
  const extraLabel = game.rule.extra.pool === "SAME" ? messages.bonusNumbers : messages.extraNumbers;

  return (
    <main className="world" data-country={game.country}>
      <div className="shell page">
        <nav className="breadcrumb" aria-label={messages.breadcrumb}>
          <Link href={routes.country(messages.lang, game.country)}>{messages.countries[game.country]}</Link>
          <span aria-hidden="true">/</span>
          <Link href={routes.game(messages.lang, game)}>{name}</Link>
        </nav>
        <section className="panel result draw-detail" aria-labelledby="draw-heading">
          <div className="result-head">
            <GameEmblem name={name} game={game} />
            <div>
              <h1 id="draw-heading">{messages.drawHeading(name, label(messages, draw))}</h1>
              <p className="meta">{messages.drawDate} <time dateTime={draw.drawDate}>{draw.drawDate}</time></p>
            </div>
          </div>
          <p className="draw-numbers">
            <NumberChips main={draw.main} extra={draw.extra} mainLabel={messages.mainNumbers} extraLabel={extraLabel} />
          </p>
          <div className="draw-pager">
            {draw.prevDrawDate && (
              <Link href={routes.draw(messages.lang, game, draw.prevDrawDate)} rel="prev">{messages.prevDrawLink}</Link>
            )}
            {draw.nextDrawDate && (
              <Link href={routes.draw(messages.lang, game, draw.nextDrawDate)} rel="next">{messages.nextDrawLink}</Link>
            )}
          </div>
          <p className="source">{messages.sources[game.country]}</p>
        </section>
        <p><Link className="button button-primary" href={routes.game(messages.lang, game)}>{messages.drawPageCta(name)}</Link></p>
      </div>
    </main>
  );
}
