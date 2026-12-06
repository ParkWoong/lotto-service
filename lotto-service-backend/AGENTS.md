# AGENTS.md — lotto-service-backend

공통 규칙 `../AGENTS.md`를 먼저 따른다. 이 파일은 백엔드에만 해당하는 것만 적는다.

## 스택 (M§4, D-01)

Java 17(toolchain 고정) · Spring Boot 4.2.0 · Gradle Wrapper · Spring MVC(servlet) · 외부 HTTP는 WebClient · JPA · MySQL 8.4 · Flyway · 패키지 루트 `com.lotto`.

## 구조 (A§4-2)

- 나라별 패키지(`japan` · `usa`)는 collector · 얇은 controller · service · vo만. 생성 · 판정 · 집계 · AI · 알림 · 채팅은 `common`.
- 외부 호출 중에는 DB 트랜잭션을 열지 않는다 (호출 → 검증 → 짧은 트랜잭션으로 저장, A§8-1).

## 실행 · 테스트

- 로컬 DB: Docker `lotto-mysql` (`127.0.0.1:3307`, D-02). 설정은 `.env.local`, 비밀번호는 `.env.secret` (Git 제외, U-01).
- 기본 빌드: `./gradlew build`. 실제 외부 호출 테스트는 `@Tag("live")`로 분리 (`./gradlew test -PincludeTags=live`, A§6-3-1).
- 외부 HTTP 테스트는 MockWebServer.
