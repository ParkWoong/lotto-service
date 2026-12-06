import { messages } from "@/messages";

export default function NumberChips({ main, extra, extraLabel = messages.extraNumbers }: {
  main: number[];
  extra: number[];
  extraLabel?: string;
}) {
  return (
    <span className="slip">
      <span className="slip-group">
        <span className="slip-label">{messages.mainNumbers}</span>{" "}
        {main.map((number) => <span key={`m${number}`} className="ball">{number}</span>)}
      </span>
      {extra.length > 0 && (
        <>
          {" "}
          <span className="slip-group">
            <span className="slip-label">{extraLabel}</span>{" "}
            {extra.map((number) => <span key={`e${number}`} className="ball ball-extra">{number}</span>)}
          </span>
        </>
      )}
    </span>
  );
}
