import type { Game } from "@/api-contract";
import { gameIcons } from "@/settings";

// 로고가 있으면 로고, 없으면 게임 이름 엠블럼. 이름은 옆 제목이 읽어 주므로 장식 처리한다.
export default function GameEmblem({ game, name }: { game: Game; name: string }) {
  const icon = gameIcons[game.game];
  return (
    <span className="emblem" aria-hidden="true">
      {/* eslint-disable-next-line @next/next/no-img-element -- 작은 로컬 SVG, next/image 최적화 대상 아님 */}
      {icon ? <img src={icon} alt="" /> : <span className="emblem-text" data-long={name.split(" ").some((word) => word.length > 7) || undefined}>{name}</span>}
    </span>
  );
}
