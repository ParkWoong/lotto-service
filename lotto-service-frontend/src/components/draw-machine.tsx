"use client";

import { useRef, useState, type CSSProperties } from "react";

// 추첨기 그림. 마우스를 올리면(터치는 누르는 동안) 공이 유리구 안을 돌고, 떼면 그 자리에서 천천히 가라앉는다.
// 장식이므로 스크린 리더에서 숨긴다.
// 공 색은 네 나라 색 + 흰색. 좌표는 유리구(중심 110,92 · 반지름 72) 안쪽만 쓴다.
const resting = [
  [84, 140], [102, 146], [120, 146], [138, 140], [75, 123],
  [93, 127], [111, 129], [129, 125], [147, 121], [102, 110],
];
const waypoints = [
  [80, 62], [140, 57], [152, 100], [68, 100], [110, 42],
  [95, 86], [130, 82], [115, 118], [60, 80], [160, 80],
];
const colors = ["white", "korea", "japan", "usa", "australia"];

// 가라앉는 시간: 공마다 조금씩 늦게 내려와 한꺼번에 툭 떨어지지 않게 한다.
const settleMs = 900;
const settleStaggerMs = 70;
const settleEasing = "cubic-bezier(0.22, 1, 0.36, 1)";

export default function DrawMachine() {
  const svg = useRef<SVGSVGElement>(null);
  const settling = useRef<Animation[]>([]);
  const [spinning, setSpinning] = useState(false);

  function spin() {
    settling.current.forEach((animation) => animation.cancel());
    settling.current = [];
    setSpinning(true);
  }

  function settle() {
    if (!spinning || !svg.current) {
      return;
    }
    setSpinning(false);
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) {
      return;
    }
    // 도는 애니메이션이 꺼지기 전 지금 위치를 읽어, 거기서 제자리로 내려오게 한다.
    const balls = Array.from(svg.current.querySelectorAll<SVGCircleElement>(".machine-ball-moving"));
    settling.current = balls.map((ball, index) => ball.animate(
      [{ transform: getComputedStyle(ball).transform }, { transform: "translate(0, 0)" }],
      { duration: settleMs + index * settleStaggerMs, easing: settleEasing },
    ));
  }

  return (
    <svg
      ref={svg}
      className="machine"
      viewBox="0 0 220 250"
      aria-hidden="true"
      focusable="false"
      data-spinning={spinning || undefined}
      onPointerEnter={(event) => event.pointerType === "mouse" && spin()}
      onPointerLeave={settle}
      onPointerDown={spin}
      onPointerUp={(event) => event.pointerType !== "mouse" && settle()}
      onPointerCancel={settle}
    >
      <path d="M 92 160 L 128 160 L 136 196 L 84 196 Z" className="machine-neck" />
      <rect x="52" y="196" width="116" height="26" rx="6" className="machine-base" />
      <path d="M 168 209 L 196 209 L 196 230" className="machine-chute" />
      <circle cx="196" cy="236" r="9" className="machine-ball" data-color="japan" />
      <circle cx="110" cy="92" r="72" className="machine-globe" />
      {resting.map(([x, y], index) => {
        const path = [index, index + 3, index + 6].map((step) => waypoints[step % waypoints.length]);
        const style = {
          "--x1": `${path[0][0] - x}px`, "--y1": `${path[0][1] - y}px`,
          "--x2": `${path[1][0] - x}px`, "--y2": `${path[1][1] - y}px`,
          "--x3": `${path[2][0] - x}px`, "--y3": `${path[2][1] - y}px`,
          animationDelay: `${-index * 0.23}s`,
        } as CSSProperties;
        return (
          <circle
            key={index}
            cx={x}
            cy={y}
            r="9"
            className="machine-ball machine-ball-moving"
            data-color={colors[index % colors.length]}
            style={style}
          />
        );
      })}
      <path d="M 66 50 A 60 60 0 0 1 104 28" className="machine-shine" />
    </svg>
  );
}
