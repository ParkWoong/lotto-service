# OPEN_QUESTIONS

| ID | 구분 | 내용 | 상태 | 해결 / 참조 |
|---|---|---|---|---|
| Q-01 | 사용자 결정 | 호주 평일 게임: Weekday Windfall(전국) vs Millionaire Medley(WA) | RESOLVED | U-09: 전국 → Weekday Windfall |
| Q-02 | 사용자 결정 | 1~2등 당첨 번호를 3주 보관 정리에서 예외로 남길지 | RESOLVED | U-03: 예외 없음, 등수별 개수만 영구 |
| Q-03 | 운영 | 미니 PC `ollama serve`를 PowerShell 수동 실행 → Windows 시작 시 자동 실행으로 바꾸기 (상시 운영 전) | OPEN | A§6-3-1 |
| Q-04 | 사용자 결정 | public 원격 저장소 이름 · 생성 시점 (~~커밋 작성자 이메일 공개 여부~~ → 공개해도 됨, 2026-12-06 사용자) | OPEN | U-02 |
| Q-05 | 데이터 확인 | 공식 원문 미확인 항목: Powerball 추첨 시각(22:59 ET) · 9개 등수, ロト6 · ロト7 등급 조건 (등급 **수** 5 · 6은 ちゃおすワールド 당첨금 칸으로 확인, T-005) (공식 페이지가 스크립트 렌더링), 楽天銀行 구매 링크 주소 (403). 사용자 브라우저 확인 또는 T-005 수집 데이터 대조 | OPEN | `harness/data-raw/T-002_rules_check.md` |

- **Q-04 해결 (2026-12-06):** 저장소 이름 `lotto-service`, public, Phase 1 완료 시 생성 · Push (사용자 승인).
