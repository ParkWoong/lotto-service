import { skyColumns } from "@/settings";

const width = 400;
const height = 240;
const pad = 20;

// 번호 하늘: 1~max 를 별 격자로 깔고, 당첨 번호를 밝은 별로 찍어 작은 수부터 잇는다. 장식이므로 숨긴다.
export default function NumberSky({ max, main = [], extra = [] }: { max: number; main?: number[]; extra?: number[] }) {
  const rows = Math.ceil(max / skyColumns);
  const point = (n: number) => ({
    x: pad + (((n - 1) % skyColumns) + 0.5) * ((width - pad * 2) / skyColumns),
    y: pad + (Math.floor((n - 1) / skyColumns) + 0.5) * ((height - pad * 2) / rows),
  });
  const path = [...main].sort((a, b) => a - b).map((n) => point(n)).map(({ x, y }) => `${x},${y}`).join(" ");

  return (
    <svg className="sky" viewBox={`0 0 ${width} ${height}`} aria-hidden="true" focusable="false">
      {Array.from({ length: max }, (_, index) => {
        const { x, y } = point(index + 1);
        return <circle key={index} cx={x} cy={y} r="1.5" className="sky-dust" />;
      })}
      {main.length > 1 && <polyline points={path} className="sky-line" />}
      {main.map((n) => {
        const { x, y } = point(n);
        return <circle key={`m${n}`} cx={x} cy={y} r="5" className="sky-star" />;
      })}
      {extra.filter((n) => n <= max).map((n) => {
        const { x, y } = point(n);
        return <circle key={`e${n}`} cx={x} cy={y} r="5" className="sky-star-extra" />;
      })}
    </svg>
  );
}
