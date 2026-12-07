"use client";

import { useState, type FormEvent } from "react";
import type { PickRequest, PickResponse } from "@/api-contract";
import { useMessages } from "@/messages/client";
import { pickCounts } from "@/settings";
import NumberSets from "./number-sets";

export default function PickForm({ endpoint, timezone, extraLabel }: { endpoint: string; timezone: string; extraLabel: string }) {
  const messages = useMessages();
  const [algorithm, setAlgorithm] = useState<PickRequest["algorithm"]>("RANDOM");
  const [count, setCount] = useState(pickCounts[0]);
  const [birthday, setBirthday] = useState("");
  const [name, setName] = useState("");
  const [result, setResult] = useState<PickResponse>();
  const [error, setError] = useState("");
  const [pending, setPending] = useState(false);

  async function generate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (pending) {
      return;
    }

    let request: PickRequest;
    switch (algorithm) {
      case "SEEDED":
        request = { algorithm, count, birthday };
        break;
      case "NAME_SEEDED":
        request = { algorithm, count, name };
        break;
      case "RANDOM":
        request = { algorithm, count };
        break;
    }

    setPending(true);
    setError("");
    setResult(undefined);
    try {
      const response = await fetch(endpoint, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(request),
      });
      if (response.status === 400) {
        // 백엔드 문구는 한국어라 쓰지 않고, 페이지 언어의 문구를 보인다 (U-10).
        setError(messages.pickInvalid);
      } else if (response.ok) {
        setResult(await response.json());
      } else {
        setError(messages.pickFailed);
      }
    } catch {
      setError(messages.pickFailed);
    } finally {
      setPending(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="pick-heading">
      <h2 id="pick-heading">{messages.picksHeading}</h2>
      <form className="pick-form" onSubmit={generate}>
        <fieldset className="field-row" disabled={pending}>
          <p>
            <label className="field">
              {messages.algorithm}{" "}
              <select value={algorithm} onChange={(event) => setAlgorithm(event.target.value as PickRequest["algorithm"])}>
                <option value="RANDOM">{messages.algorithms.RANDOM}</option>
                <option value="SEEDED">{messages.algorithms.SEEDED}</option>
                <option value="NAME_SEEDED">{messages.algorithms.NAME_SEEDED}</option>
              </select>
            </label>
          </p>
          {algorithm === "SEEDED" && (
            <p>
              <label className="field">
                {messages.birthday}{" "}
                <input
                  type="date"
                  max={new Intl.DateTimeFormat("sv-SE", { timeZone: timezone, year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date())}
                  required
                  autoComplete="off"
                  value={birthday}
                  onChange={(event) => setBirthday(event.target.value)}
                />
              </label>
            </p>
          )}
          {algorithm === "NAME_SEEDED" && (
            <p>
              <label className="field">
                {messages.name}{" "}
                <input required autoComplete="off" value={name} onChange={(event) => setName(event.target.value)} />
              </label>
            </p>
          )}
          <p>
            <label className="field">
              {messages.pickCount}{" "}
              <select value={count} onChange={(event) => setCount(Number(event.target.value))}>
                {pickCounts.map((count) => <option key={count} value={count}>{count}</option>)}
              </select>
            </label>
          </p>
          <button className="button button-primary" type="submit">{pending ? messages.generating : messages.picks}</button>
        </fieldset>
      </form>
      {error && <p className="alert" role="alert">{error}</p>}
      {!result && !error && <p className="state">{messages.pickEmpty}</p>}
      {result && (
        <>
          <p className="meta">{messages.targetDraw} <time dateTime={result.drawDate}>{result.drawDate}</time></p>
          <NumberSets sets={result.sets} extraLabel={extraLabel} />
        </>
      )}
    </section>
  );
}
