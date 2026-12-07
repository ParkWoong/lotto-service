# 동행복권 로또 6/45 API 확인 (2026-12-07, Claude)

- 주소: `GET https://www.dhlottery.co.kr/lt645/selectPstLt645InfoNew.do` (당첨결과 페이지 `/lt645/result`의 스크립트가 부르는 내부 JSON, 문서 없음 · 바뀔 수 있음)
- `robots.txt`: `/resources/` · `/winImages/`만 Disallow → 이 경로는 허용
- 응답: `{"resultCode":null,"resultMessage":null,"data":{"list":[...]}}`, 회차 **내림차순**, 한 번에 최대 10개. 샘플: `T-014_dhlottery_sample.json`
- 필드: `ltEpsd`(회차) · `ltRflYmd`(추첨일 `yyyyMMdd`) · `tm1WnNo`~`tm6WnNo`(본번호) · `bnsWnNo`(보너스). 나머지(당첨금 등)는 안 씀

| 요청 | 결과 |
|---|---|
| `srchDir=center&srchLtEpsd=1` | 10 ~ 1 |
| `srchDir=center&srchLtEpsd=1200` | 1204 ~ 1195 (기준 -5 ~ +4) |
| `srchDir=latest&srchCursorLtEpsd=1240` | 1250 ~ 1241 (커서 **다음** 회차부터 최대 10개) |
| `srchDir=latest&srchCursorLtEpsd=1248` | 1253 ~ 1249 |
| `srchDir=latest&srchCursorLtEpsd=1253`(최신) | `[]` |
| `srchDir=older&srchCursorLtEpsd=11` | 10 ~ 1 |
| `srchDir=latest&srchCursorLtEpsd=0` · `center`(회차 없음) · `center&srchLtEpsd=99999` · `older&srchCursorLtEpsd=99999` | `[]` |
| `srchDir=latest&srchCursorLtEpsd=1` | **60초 넘게 응답 없음** (연속 요청 직후, 원인 미확인) |

- 2026-12-07 기준 최신 1253회(2026-12-05). 백필 = `center&srchLtEpsd=1` 한 번 + `latest` 커서로 약 125번.
