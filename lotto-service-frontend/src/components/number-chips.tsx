export default function NumberChips({ main, extra, mainLabel, extraLabel }: {
  main: number[];
  extra: number[];
  mainLabel: string;
  extraLabel: string;
}) {
  return (
    <span className="slip">
      <span className="slip-group">
        <span className="slip-label">{mainLabel}</span>{" "}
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
