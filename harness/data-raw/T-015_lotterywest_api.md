# T-015 Lotterywest API 실측 (2026-12-07)

- `GET https://www.lotterywest.wa.gov.au/api/games` → 200, JSON 72KB, 인증 없음. `robots.txt`: `Allow: /`. 요청 3번만 함.
- 원본: `T-015_lotterywest_games.json` (같은 폴더).
- 구조: `data.{게임ID}.{title, upcoming_draw, results[10], suspended}`. 게임마다 **최근 10회만**, 최신이 앞(내림차순).
- `results[]`: `draw_num`(int) · `draw_date`(`yyyy-MM-dd`, 현지 날짜) · `winning_numbers`(`{"1":"15",...}` 문자열, **뽑힌 순서**, 정렬 아님) · `supplementary_numbers`(같은 모양, 없으면 `{}`) · `division_matrix` · `divisions`(당첨금 — 저장 안 함).
- `divisions.*.winners`는 전국 당첨자 수, `wa`는 그중 서호주 → 전국 공동 추첨.

| ID | title | 본 | 보조 | 요일 (10회 실측) | division_matrix |
|---|---|---|---|---|---|
| 5127 | Saturday Lotto | 1~45 × 6 | 2 (같은 풀) | 토 | `[[6,0],[5,1],[5,0],[4,0],[3,1],[3,0]]` |
| 5130 | OZ Lotto | 1~47 × 7 | 3 (같은 풀) | 화 | `[[7,0],[6,1],[6,0],[5,1],[5,0],[4,0],[3,1]]` |
| 5132 | Powerball | 1~35 × 7 | Powerball 1~20 × 1 (별도 풀) | 목 | `[[7,1],[7,0],[6,1],[6,0],[5,1],[4,1],[5,0],[3,1],[2,1]]` |
| 5237 | Set for Life | 1~44 × 7 | 2 (같은 풀) | 매일 | `[[7,0],[6,1],[6,0],[5,1],[5,0],[4,1],[4,0],[3,1]]` |
| 5303 | Millionaire Medley | 1~45 × 6 | 2 (같은 풀) | 월 · 수 · 금 | `[[6,0],[5,1],[5,0],[4,0],[3,1],[1,2]]` |

- 범위 최대값(47 · 35 · 44 · 45)은 10회 실측 + A§3 표와 일치. Powerball 별도 풀 1~20은 A§3 기준(실측 최대 16).
- **Weekday Windfall = Millionaire Medley:** Lotterywest에 Weekday Windfall이라는 게임은 없다. Millionaire Medley가 월 · 수 · 금, 회차 번호가 Weekday Windfall과 같은 체계(4787~4791), 4787 · 4788 · 4789회 1등 전국 당첨자 수 · 상금(1 · 2 · 2명, $2,000,000)이 ozlotteries.com Weekday Windfall 결과 검색 요약과 일치 → 서호주 이름의 같은 추첨으로 판단. 번호 자체 대조는 ozlotteries가 403이라 못 함 (우회 안 함).
- Monday Lotto · Wednesday Lotto: 마지막 결과 2024-05-13 · 05-15, `upcoming_draw` 없음 (종료).
- Super66 · Cash 3: 이 서비스 대상 아님.
- **엔진 한계:** 등수 판정은 "본 개수 정확히 같고 보조 ≥". Millionaire Medley 6등 `[1,2]`은 공식 표현상 "본 1~2개 + 보조 2개"일 수 있는데 `[2,2]`는 잡지 못한다 (미확인, 6등이라 화면 1~5등 표에는 영향 없음).
