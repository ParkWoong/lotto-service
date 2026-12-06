"use client";

import { useState } from "react";
import type { Numbers } from "@/api-contract";
import { messages } from "@/messages";
import NumberChips from "./number-chips";

function formatNumbers({ main, extra }: Numbers) {
  const mainText = `${messages.mainNumbers} ${main.join(", ")}`;
  return extra.length ? `${mainText} · ${messages.extraNumbers} ${extra.join(", ")}` : mainText;
}

export default function NumberSets({ sets }: { sets: Numbers[] }) {
  const [copyStatus, setCopyStatus] = useState("");
  const lines = sets.map(formatNumbers);

  async function copy(text: string) {
    try {
      await navigator.clipboard.writeText(text);
      setCopyStatus(messages.copied);
    } catch {
      setCopyStatus(messages.copyFailed);
    }
  }

  return (
    <>
      <ol className="sets">
        {lines.map((line, index) => (
          <li key={index}>
            <p><NumberChips main={sets[index].main} extra={sets[index].extra} /></p>
            <button
              className="button button-small"
              type="button"
              aria-label={`${messages.setNumber(index + 1)} ${messages.copy}`}
              onClick={() => void copy(line)}
            >
              {messages.copy}
            </button>
          </li>
        ))}
      </ol>
      <div className="sets-actions">
        <button className="button button-small" type="button" onClick={() => void copy(lines.join("\n"))}>{messages.copyAll}</button>
        <p className="meta" role="status">{copyStatus}</p>
      </div>
    </>
  );
}
