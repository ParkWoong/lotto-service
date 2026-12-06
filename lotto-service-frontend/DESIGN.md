# DESIGN — lotto-service-frontend (T-010)

Hallmark 2.0 `redesign` · full · app scope. 테마 **Carnival**(cold-snap): 옅은 살구색 종이, 진한 잉크, 2px 테두리, 번지지 않는 4px 잉크 그림자. 화면을 만든 Claude가 관리하며, 바꿀 때는 이 문서와 `src/app/tokens.css`를 먼저 고친다.

## 원칙

- **정직한 톤:** 확률이 오른다는 인상을 주는 요소(반짝임 · 행운 아이콘 · 강조 애니메이션)를 두지 않는다. 고지 문구는 모든 화면 하단 띠에.
- **시그니처 — 번호 쪽지:** 번호는 잉크 테두리 정사각 칩(`.ball`) + 작은 잉크 그림자. 추가 · 보너스 번호는 두 번째 강조색(`.ball-extra`). 본번호 · 추가 번호는 그룹(`.slip-group`)째로 줄바꿈.
- **색:** 토큰만 쓴다 (`tokens.css`). 첫 강조색(머스터드)은 주 행동 버튼에만, 두 번째(옥스블러드)는 구분선 · 링크 밑줄 · 포커스 · 추가 번호.
- **글꼴:** 시스템 한국어 글꼴(`-apple-system`, Apple SD Gothic Neo, Malgun Gothic, Noto Sans KR). 외부 글꼴 요청 없음.
- **표면:** 패널(`.panel`) = 2px 잉크 테두리 + 하드 그림자. 카드 안 카드 금지. 반경 2px.
- **컨트롤:** 높이 40px(작은 버튼 32px), 8가지 상태(hover · active 눌림 · focus-visible 링 · disabled 채움 · 잉크 · 커서). 움직임은 색과 눌림(transform)만.
- **레이아웃:** 폭 1120px 가운데. 게임 페이지는 960px 이상에서 본문(번호 만들기 · AI 추천) + 300px 옆 칸(규칙 · 구매 · 출처), 그 아래는 한 줄.

## 파일

- `src/app/tokens.css` — 색 · 글꼴 · 간격 토큰 (Hallmark 스캐폴드, 글꼴만 시스템으로 교체)
- `src/app/base.css` — 기본 규칙 (overflow-x: clip, focus-visible, reduced-motion)
- `src/app/globals.css` — 화면 규칙. 첫 줄 Hallmark 스탬프
- `.hallmark/log.json` — 디자인 기록 (스크린샷 · before 기록은 Git 제외)

## 남은 것 (주인 확인)

- 채팅 기록이 비었을 때 안내 문구 없음 (빈 상태 로직이 없어 만들지 않음).
- 표는 좁은 화면에서 가로 스크롤.
