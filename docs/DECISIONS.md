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
