# DECISIONS

> AI(Claude · Codex)가 내린 기술 결정. 사용자 확정 사항은 `memory/USER_REQUIREMENTS.md`. 기존 항목은 지우지 않고 `~~취소선~~ → D-yy로 대체`로 남긴다.

## D-01 Spring Boot 4.2.0 (2026-12-06, T-000)
- **결정:** Spring Boot 4.2.0, Gradle Wrapper 9.9.3, Java toolchain 17.
- **이유:** 2026-12-06 Maven Central 기준 최신 GA. Boot 4는 Java 17을 최소 버전으로 지원한다.
- **대안:** 4.1.3 (출시가 더 오래돼 안정적이지만 최신이 아님). 4.2.0에서 막히는 라이브러리가 나오면 4.1.x로 내리고 D-xx로 기록한다.
- **주의:** Boot 4는 Jackson 3 · 모듈별 starter를 쓴다. 3.x 기준 예제를 그대로 옮기지 않는다.

## D-02 개발용 MySQL은 전용 Docker 컨테이너 (2026-12-06, T-000)
- **결정:** `mysql:8.4` 컨테이너 `lotto-mysql`, `127.0.0.1:3307`, 이름 있는 볼륨 `lotto-mysql-data`. root 비밀번호는 무작위(`MYSQL_RANDOM_ROOT_PASSWORD`), 앱은 `lotto` 사용자만 쓴다(비밀번호는 사용자 지정). 접속 정보는 `lotto-service-backend/.env.local`, 비밀번호는 `.env.secret`(U-01).
- **이유:** 버전을 8.4로 정확히 맞추고(Homebrew는 9.5), 기존 `mysql-local`(3306)과 데이터 · 포트가 섞이지 않게 한다. 로컬호스트에만 열어 둔다.
- **대안:** Homebrew `mysql@8.4` (버전 관리가 번거로움), 기존 `mysql-local` 재사용 (다른 프로젝트 데이터와 섞임).

## D-03 `draw_pick_stats`에 일치 수 합계, `total_picks` 컬럼 없음 (2026-12-06, T-002)
- **결정:** (회차, 알고리즘, 등수)별 `pick_count`와 `matched_main_sum` · `matched_extra_sum`을 저장한다. 낙첨도 `prize_rank = 0` 행으로 남긴다. 총 개수는 `SUM(pick_count)`.
- **이유:** 원본 `pick`은 21일 뒤 지워지므로(U-03), "AI vs 랜덤 평균 일치 수"(A§6-4 L1)를 나중에 계산하려면 합계가 남아 있어야 한다. 총 개수는 행 합으로 나오므로 따로 두면 중복이다.
- **대안:** A§5-3대로 `total_picks` 컬럼 (값 중복, 평균 일치 수 계산 불가).

## D-04 과거 규칙 시대는 범위만, 등수표는 현재 시대만 (2026-12-06, T-002)
- **결정:** 게임 규칙의 과거 시대는 수집 데이터 검증용 범위 · 개수만 갖고, `divisions`는 현재 시대에만 둔다. 등수표 의미는 `[본번호 일치 수(정확히), 추가 번호 일치 수(이상)]`, 위에서부터 처음 맞는 것이 등수.
- **이유:** 서비스가 만드는 번호는 항상 미래 회차 대상이라 과거 시대의 등수표로 판정할 일이 없다. "이상" 조건 하나로 ロト7 6등(3 + 보너스 1~2개)과 별도 풀 게임을 같은 엔진으로 처리한다.
- **대안:** 시대마다 전체 등수표 (확인할 수 없는 과거 등수 조건을 만들어 넣게 됨).

## D-05 번호는 오름차순 쉼표 문자열로 저장 (2026-12-06, T-002)
- **결정:** `main_numbers` · `extra_numbers`를 `"3,11,19,25,38,42"` 형식 `VARCHAR`로 저장하고, 변환은 엔티티 한 곳에서 한다.
- **이유:** 번호 단위로 검색 · 조인하지 않는다. 판정 · 통계는 회차 단위로 읽어 메모리에서 계산한다. 컬럼 하나 · 변환 하나로 끝난다.
- **대안:** MySQL JSON 컬럼 (JPA 매핑 · 검증이 더 필요), 번호별 정규화 테이블 (행 수 6~7배, 이득 없음).

## D-06 시각은 UTC `LocalDateTime`을 변환 없이 저장 (2026-12-06, T-005)
- **결정:** 코드가 `LocalDateTime.now(ZoneOffset.UTC)`로 UTC 값을 만들고, `hibernate.jdbc.time_zone`은 쓰지 않는다. 회귀 테스트 `storesUtcTimestampsWithoutTimeZoneShift`가 DB 값과 `UTC_TIMESTAMP()` 차이를 확인한다.
- **이유:** 이 설정은 `LocalDateTime`을 JVM 기본 시간대(KST)로 보고 UTC로 다시 바꿔서, 이미 UTC인 값이 9시간 앞당겨 저장됐다 (실제 수집에서 발견). API는 읽을 때 반대로 바꿔 정상처럼 보였지만 SQL 비교 · 보관 정리 기준이 틀어진다.
- **추가 (T-006):** JDBC URL의 `serverTimezone=UTC`도 같은 이중 변환을 일으킨다 (Testcontainers URL에 붙여 재현: 32,400초 차이). URL에 넣지 않는다.
- **대안:** 엔티티를 `Instant`로 바꾸고 설정 유지 (엔티티 6개 · 테스트 수정, 이득 같음), JVM 기본 시간대를 UTC로 고정 (실행 환경마다 설정 필요).

## D-07 블루-그린은 Caddy proxy + 색별 Compose 서비스, 로직은 deploy.ps1 (2026-12-10, T-029)
- **결정:** `backend` · `frontend`를 blue · green 두 벌(profiles)로 두고, 앞단 Caddy가 운영 색으로 연결한다. 전환은 `active.caddy`를 다시 쓰고 `caddy reload`. 배포(빌드 · 컨테이너 생성 · 전환 · 복귀)는 Jenkins `Jenkinsfile` 단계가 docker compose로 직접 한다(사용자 요구, U-18). `deploy.ps1`은 같은 흐름의 예비 수단.
- **이유:** reload는 컨테이너를 다시 만들지 않아 연결이 끊기지 않는다(시험: 배포 · 복귀 요청 실패 0). Caddy는 설정 몇 줄 · 기성 이미지. 단계가 Jenkins 화면에 보이고 실패 지점 · 정리(post)가 파이프라인에 남는다. 대가: 여러 단계에 걸친 실행 잠금은 못 쥔다 → Plan에서 잠금이 비었는지 확인 + 04:30 백업 시간 금지. 대기 색을 멈춰 두면 복귀가 빌드 없이 약 1분.
- **대안:** nginx(설정이 더 길다) · Traefik(라벨 기반, 구성 요소 증가) · Docker 네트워크 별칭만 바꾸기(DNS 캐시 · 두 컨테이너 동시 응답) · Cloudflare 경로를 배포마다 바꾸기(API 토큰 필요, 전파 지연) · 로직을 `deploy.ps1` 하나에 두고 Jenkins는 호출만(처음 구현안 — 사용자가 Jenkins 파이프라인이 컨테이너까지 직접 만드는 쪽을 택함).