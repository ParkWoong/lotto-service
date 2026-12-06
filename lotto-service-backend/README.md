# Lotto Service 백엔드

Java 17에서 백엔드 디렉터리를 작업 위치로 사용한다. Docker MySQL 준비, 환경 변수와 관리자 API 예제는 [루트 실행 가이드](../README.md#로컬-실행)를 참고한다.

```sh
GRADLE_USER_HOME="$PWD/.gradle-home" ./gradlew build
GRADLE_USER_HOME="$PWD/.gradle-home" ./gradlew bootRun --args='--spring.profiles.active=local'
```

빌드의 MySQL 통합 테스트는 Docker와 MySQL 8.4 이미지를 사용한다. Ollama 실호출은 `./gradlew test -PincludeTags=live`로 따로 실행한다. 원격 Ollama를 테스트할 때는 실행 셸의 `OLLAMA_URL`과 `OLLAMA_MODEL`을 사용한다.

로컬 기동 후 `/actuator/health`에서 상태를 확인한다. Swagger UI는 `/swagger-ui/index.html`에 있으며, `prod`에서는 OpenAPI와 함께 비활성화된다.

## 로컬 프로필

로컬 실행에 필요한 `src/main/resources/application-local.yml`은 Git에서 제외한다. 새 체크아웃에서 아래 설정을 해당 파일에 추가한다.

```yaml
spring:
  config:
    import:
      - "optional:file:.env.local[.properties]"
      - "optional:file:.env.secret[.properties]"
  datasource:
    url: ${DB_URL:jdbc:mysql://127.0.0.1:3307/lotto}
    username: ${DB_USERNAME:lotto}
    password: ${DB_PASSWORD}
```

env 파일과 키 목록은 [루트 README](../README.md#환경-변수-lotto-service-backend)를 따른다 (U-01). 스케줄러와 AI는 각각 `SCHEDULER_ENABLED`, `AI_ENABLED`로 켠다. 배치 순서와 저장 흐름은 [FLOW](../docs/FLOW.md)를 참고한다. 검증이 끝나면 백엔드 서버를 종료한다.

`DATETIME(3)`에 매핑되는 엔티티의 `LocalDateTime`은 UTC 기준으로 사용한다. `drawDate`는 게임 현지 날짜다.
