# AGENTS.md — Lotto Service 공통 개발 규칙

모든 에이전트(Claude, Codex)가 따르는 공통 규칙이다.
진행 방식은 `docs/MASTER_PROMPT.md`(이하 **M§n**), 설계 원문은 `docs/ARCHITECTURE.md`(이하 **A§n**). 내용을 복제하지 말고 섹션 번호로 참조한다.

## 0. 공유 작업 공간

- Claude와 Codex는 같은 로컬 디렉터리(`~/Desktop/lotto-service`)를 쓴다. 정보 공유는 `memory/` · `docs/` · `harness/` 파일로 한다.
- 역할: Claude = 설계 · 지시 · 리뷰 · 커밋 · 문서 관리 · 웹 디자인, Codex = 구현 · 테스트 (M§2).
- 같은 파일을 둘이 동시에 수정하지 않는다. 진행 중 Task의 수정 가능 파일은 그 담당자 소유다 (`harness/TASKS.md`).
- **이 저장소는 public이다.** 비밀값은 `lotto-service-backend/.env.secret`에만 둔다 (U-01, §5).

## 1. 작업 시작 시 읽을 것 (이 순서, 필요한 것만)

1. `memory/CONTEXT.md` — 현재 상태
2. `harness/TASKS.md` — 내 Task의 범위 · 완료 조건 · 수정 가능 파일
3. Task에 적힌 참조 문서만 (A§n, M§n)
4. 하위 프로젝트 작업 시 그 프로젝트의 `AGENTS.md`

관련 없는 디렉터리를 탐색하지 않는다.

## 2. 작업 규칙

- Task ID 없이 코드를 바꾸지 않는다. 수정 가능 파일 범위 밖은 건드리지 않는다.
- 상태는 `TODO | IN_PROGRESS | DONE | PARTIAL | BLOCKED | FAILED`만 쓴다. 미완료를 DONE으로 적지 않는다.
- 코드 작성 완료 ≠ 테스트 통과. 실행하지 않은 테스트를 성공으로 적지 않는다.
- Mock 성공을 실제 외부 수집 성공으로 보고하지 않는다.
- 확인하지 않은 API 응답 · 데이터를 만들어내지 않는다. 모르면 미확인으로 둔다.
- 같은 오류로 같은 시도를 반복하지 않는다. 2회 실패 시 원인과 함께 BLOCKED/FAILED.
- 설계와 다르게 구현해야 할 이유를 찾으면 임의로 바꾸지 않고 보고서 "발견된 문제"에 적는다 (M§8-1).
- 긴 로그 · API 원본은 `harness/data-raw/`에 저장하고 문서엔 경로만.
- 보고는 M§7 형식. Codex는 커밋하지 않는다 (샌드박스에서 `.git` 쓰기 불가) — 변경 파일 목록을 보고하면 Claude가 리뷰 후 커밋한다.
- 포니테일 `full`: 요구된 것을 가장 작은 완성형 코드로. 단 **하드코딩 금지(§5)가 포니테일보다 우선**이다.

## 3. 금지 사항 (사용자 승인 필요)

- 유료 서비스 가입, 원격 저장소 생성 · Push, 외부 서버 배포
- 접근 제한 우회 (User-Agent 위장, 자동화 브라우저로 차단 회피 등)
- 기존 파일 · 데이터의 파괴적 삭제, `.env.secret` 수정
- `memory/USER_REQUIREMENTS.md`의 확정 사항 변경
- 비밀값을 파일 · 로그 · 커밋에 기록
- 서버를 띄운 채 작업 종료 (검증 후 8080 · 3000 포트 해제)

## 4. 코드 스타일 (사용자 기존 프로젝트 기준)

사용자의 기존 Spring 프로젝트 스타일을 따른다. 기능 · 성능 차이가 없다면 아래 어노테이션 · 패턴을 우선 쓰고, 필요한 경우에만 다른 것을 추가한다.

### 4.1 포맷

- 들여쓰기: **스페이스 4칸** (탭 금지)
- 중괄호: 같은 줄에 연다 (K&R) — `public void run() {`
- 와일드카드 import 금지. import 그룹 순서: 프로젝트 내부(`com.lotto`) → static → `java.*` → `org.springframework.*` · `jakarta.*` → 서드파티(lombok, reactor, io.netty 등), 그룹 사이 한 줄 공백
- 클래스 선언 다음 필드 전에 빈 줄 하나, 메서드 사이 빈 줄 하나
- 메서드 본문 첫 줄 앞에 빈 줄을 두어도 된다 (기존 스타일). 논리 단위 사이는 빈 줄로 구분
- 지역 변수 · 파라미터는 재할당하지 않으면 `final`을 붙인다
- 빌더 · 스트림 · WebClient 체인은 점(`.`)으로 시작하는 줄 단위로 끊는다

```java
final ErrorResponse error = ErrorResponse
        .builder()
        .code(ErrorCode.INVALID_REQUEST.getCode())
        .message(message)
        .build();
```

- 상수: `private static final` + UPPER_SNAKE_CASE
- 로그: `@Slf4j`의 `log`, 한 줄 형식 `log.info("[TAG] key: {}, key2: {}", v1, v2);` — 문자열 연결 금지, 민감정보 마스킹
- **수집 · 저장 · AI 호출 로그 (U-04):** 작업 단위의 시작 · 결과는 **여러 줄 블록**(텍스트 블록 + `{}` 자리표시자, 키 정렬)으로 읽기 좋게 남긴다. 건별 반복 로그는 `debug` 한 줄. AI 응답 원문은 `debug`로 앞부분만 (길이는 설정값). 웹훅 URL · 토큰 · 비밀번호는 남기지 않는다.

```java
log.info("""

        [COLLECT] 수집 완료
          game     : {}
          fetched  : {}
          inserted : {}
          latest   : {}
          elapsed  : {}ms""", game, fetched, inserted, latestDrawDate, elapsedMs);
```

  | 태그 | 남길 때 |
  |---|---|
  | `[COLLECT]` | 수집 시작 · 원본 받음(건수 · 크기 · 소요) · 검증 실패(이유) · 저장 결과(새 회차 · 건너뜀 · 최신 회차) |
  | `[GRADE]` · `[STATS]` · `[CLEANUP]` | 판정 · 집계 · 보관 정리 결과(대상 회차 · 건수) |
  | `[AI]` | `/api/tags` 확인 결과 · 요청(게임 · 대상 회차 · 모델 · 프롬프트 길이) · 응답(소요 · 토큰 · 전략 값 · fallback 여부와 이유) · 재시도 |
  | `[SCHEDULER]` | 배치 시작 · 끝 · 전체 소요 |
  | `[NOTIFY]` | Slack 전송 결과 (URL 제외) |

### 4.2 우선 사용 어노테이션

| 용도 | 어노테이션 |
|---|---|
| Lombok | `@Getter`, `@Setter`(DTO · 설정 클래스), `@Builder`, `@Builder.Default`, `@RequiredArgsConstructor`, `@NoArgsConstructor`, `@AllArgsConstructor`, `@ToString`, `@Slf4j` |
| 의존성 주입 | `@RequiredArgsConstructor` + `private final` 필드 (생성자 주입). 필드 `@Autowired` 쓰지 않음 |
| 스테레오타입 | `@Service`, `@Repository`, `@Component`, `@RestController` |
| 설정 | `@Configuration`, `@Bean`, `@ConfigurationProperties` + `@ConfigurationPropertiesScan`, `@ConditionalOnProperty` (기능 on/off, 예: 스케줄러), `@Profile` |
| Web | `@GetMapping`, `@PostMapping`, `@RequestMapping`, `@RequestParam`, `@PathVariable`, `@RequestBody`, `@RequestHeader` |
| 검증 | `@Valid`, `@Validated`, `@NotBlank`, `@NotNull`, `@Size` |
| 예외 | `@ControllerAdvice` + `@ExceptionHandler`, 핸들러는 `ResponseEntity<ErrorResponse>` 반환 |
| JPA | `@Entity`, `@Table(name = "...")`, `@Id`, `@Column`, `@Lob` — `jakarta.persistence` |
| 스케줄 · 비동기 | `@EnableScheduling`, `@Scheduled`, `@EnableAsync`, `@Async`, `@EventListener` |

필요하면 이유를 분명히 하고 추가: `@Transactional`, `@GeneratedValue`, `@Enumerated`, `@Operation`(springdoc), 테스트용 `@SpringBootTest` · `@DataJpaTest` · `@Tag("live")` 등.

### 4.3 지양

- `@Data` — `@Getter` / `@Setter`를 명시적으로
- 엔티티의 무분별한 `@Setter` — 변경은 의미 있는 메서드로
- 인터페이스 + Impl 한 쌍뿐인 추상화, 요구 없는 옵션
- RestTemplate / RestClient — 외부 HTTP는 WebClient (A§8-1)
- 나라별 패키지에 공통 로직 복사 — 엔진은 `common` (A§4-2)

## 5. 설정 규칙 (A§12, 하드코딩 금지)

- **코드에 두지 않는 것:** URL · 경로 · cron · 숫자 제한값 · 쿼리 문자열 · AI 프롬프트 · 사용자 메시지.
- yml: `application.yml`(공통) + `application-local.yml` · `-dev.yml` · `-prod.yml` (· `-test.yml`). 바인딩은 `common/properties`의 `@ConfigurationProperties` + `PropertiesConfig`(`@ConfigurationPropertiesScan`). 흩어진 `@Value` 대신 이것을 쓴다.
- API 경로: `@GetMapping("${lotto.api.path.xxx}")`.
- 쿼리: 파생 메서드(`findBy…`) 우선, JPQL은 `META-INF/jpa-named-queries.properties`. Java 안 `@Query` 문자열 금지.
- 문구: 오류 메시지 `messages.properties`, AI 프롬프트 `resources/prompts/`.
- 스키마: Flyway `V{n}__{설명}.sql`, `ddl-auto: validate`. 적용된 마이그레이션은 수정하지 않는다.
- **env 파일 (U-01):** 위치 `lotto-service-backend/`.

  | 파일 | 내용 | Git |
  |---|---|---|
  | `.env.local` | 로컬 프로필 설정 | 제외 |
  | `.env.dev` · `.env.prod` | 프로필 설정, **비밀값 금지** | 커밋 |
  | `.env.secret` | 비밀값만 (`DB_PASSWORD` · `SLACK_WEBHOOK_URL` · `ADMIN_TOKEN`) | 제외 |

  yml은 `${DB_PASSWORD}`처럼 이름만 쓴다. 템플릿(`*.example`) 파일은 만들지 않고 키 목록은 README에 적는다.

## 6. Git (M§5)

- 브랜치: `main`(안정), `dev`(작업). 작업은 모두 `dev`. `main` 병합은 Phase 완료 시 사용자 승인 후.
- 커밋은 Task 하나당 하나. Conventional Commits, **요약 · 본문 한국어**, 끝에 Task ID (변경 관리면 원인 ID도: `[T-011][D-04]`).
  - type: `feat` · `fix` · `docs` · `refactor` · `test` · `chore` · `style` · `perf` / scope: `backend` · `frontend` · `harness` · `docs` · `infra`
- 관련 문서(memory, harness)와 코드 변경은 같은 커밋에.
- README와 저장소 문서는 한국어.
- Push · 원격 저장소 생성은 사용자 승인 후에만.
