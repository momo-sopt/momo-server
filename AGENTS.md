# AGENTS.md

MOMO는 공연을 마친 팬들이 함께 택시를 타고 귀가할 사람을 찾는 PLAY SOPT 39기 앱잼 서비스입니다.
이 저장소는 공연별 귀가팟 모집·참여, 예상 택시비 안내, 귀가팟 채팅을 담당할 Spring Boot 서버입니다.

## 현재 구성과 실행

- [build.gradle](build.gradle) 기준으로 Java 21, Spring Boot 4.2.1, Spring Web MVC, SpringDoc OpenAPI 3.2.1, Lombok, Gradle Wrapper를 사용합니다.
- 현재 구현 범위는 공통 응답 및 예외 처리, 도메인별 JPA 엔티티와 저장소, Flyway 초기 마이그레이션입니다.
- Spring Data JPA와 PostgreSQL을 사용합니다. [공통 설정](src/main/resources/application.yml)에 따라 세 환경 모두 Flyway가 마이그레이션을 실행한 뒤 Hibernate가 `ddl-auto: validate`로 매핑을 검증합니다.
- **로컬 개발** 시 PostgreSQL에 빈 `momo` 데이터베이스를 만듭니다. 저장소 루트에서 `.env.example`을 `.env`로 복사하고 로컬 포트, 사용자명, 비밀번호를 입력합니다. 환경변수로 직접 지정해도 됩니다. 기본 프로필은 `local`입니다. 기존 DB 전환 절차는 [JPA 안내서](docs/jpa.md)를 참고합니다.
- **서버 배포** 시 개발 서버는 `SPRING_PROFILES_ACTIVE=dev`, 운영 서버는 `SPRING_PROFILES_ACTIVE=prod`로 지정합니다. 각 서버에 해당 환경의 `DB_URL`(SSL을 사용하는 JDBC URL), `DB_USERNAME`, `DB_PASSWORD`를 런타임 환경변수로 주입합니다. 두 서버는 서로 다른 DB를 사용하며 로컬 `.env`를 읽지 않습니다.
- 기본 컨텍스트 테스트는 데이터 소스와 Flyway를 비활성화합니다. PostgreSQL 통합 테스트는 별도 `momo_test` DB에 마이그레이션을 적용합니다.
- Validation 스타터는 아직 없습니다. 카카오 로그인, NAVER Maps, WebSocket/STOMP, Docker, GitHub Actions 배포는 도입 전에 실제 설정과 팀 결정을 확인합니다.

| 작업 | Windows PowerShell | macOS / Linux |
| --- | --- | --- |
| 로컬 실행 | `.\gradlew.bat bootRun` | `./gradlew bootRun` |
| 테스트 | `.\gradlew.bat test` | `./gradlew test` |
| 테스트 및 실행 JAR 생성 | `.\gradlew.bat clean test bootJar` | `./gradlew clean test bootJar` |

| 프로필 | Swagger UI 및 OpenAPI | 기본 로그 | `com.momo.server` 로그 |
| --- | --- | --- | --- |
| [local](src/main/resources/application-local.yml) | 활성화 | INFO | DEBUG |
| [dev](src/main/resources/application-dev.yml) | 활성화 | INFO | INFO |
| [prod](src/main/resources/application-prod.yml) | 비활성화 | WARN | INFO |

[로컬 Swagger UI](http://localhost:8080/swagger-ui/index.html)와 개발 서버의 `/swagger-ui/index.html`에서 명세를 확인합니다. 두 환경의 OpenAPI 경로는 `/v3/api-docs`입니다. 운영에서는 WebJars를 통한 Swagger UI 접근도 막기 위해 기본 정적 리소스 매핑을 끕니다.

Hibernate SQL 문장은 로컬에서만 DEBUG로 기록하고 바인딩 값은 기록하지 않습니다.

## 패키지 구조

기본 패키지는 `com.momo.server`입니다. 단일 애플리케이션 안에서 도메인별로 Controller, Service, Repository를 구분합니다.
아래는 `party`(귀가팟)를 추가할 때의 예시입니다. **`dto`와 `controller`는 같은 깊이에 둡니다.**

```text
com.momo.server
├── MomoServerApplication.java
├── global/
│   ├── code/                 # ErrorCode, SuccessCode, GlobalErrorCode
│   ├── dto/                  # CommonResponse
│   └── exception/            # BusinessException, GlobalExceptionHandler
├── domain/
│   └── party/
│       ├── controller/
│       │   ├── PartyApi.java
│       │   └── PartyController.java
│       ├── dto/
│       │   ├── request/      # PartyCreateRequest.java
│       │   └── response/     # PartyDetailResponse.java
│       ├── service/          # PartyService.java
│       ├── repository/       # PartyRepository.java
│       ├── entity/           # Party.java, 관련 enum
│       ├── code/             # PartySuccessCode.java, PartyErrorCode.java
│       └── exception/        # PartyNotFoundException.java
└── infrastructure/
    ├── kakao/
    └── naver/
```

- `auth`, `member`, `concert`, `party`, `chat`, `notification`은 기능을 구현할 때 필요한 패키지만 만듭니다.
- 도메인 간 의존은 한 방향으로 유지합니다. 외부 API 호출과 공급자별 응답 형식은 `infrastructure`에서 처리합니다.
- `global`에는 도메인 간에 공유하는 코드만 둡니다. 도메인별 요청·응답 DTO는 해당 도메인에 둡니다.

### 귀가팟 패키지 의존 관계 (설계 예시)

```mermaid
flowchart LR
    subgraph Party["domain.party"]
        subgraph Controller["controller"]
            Ctrl[PartyController] -. implements .-> Api[PartyApi]
        end
        subgraph Dto["dto"]
            Req[request.PartyCreateRequest]
            Res[response.PartyDetailResponse]
        end
        Ctrl --> Svc[service.PartyService]
        Api --> Req
        Api --> Res
        Svc --> Res
        Svc --> Repo[repository.PartyRepository]
        Repo --> Entity[entity.Party]
    end
    Ctrl --> Common[global.dto.CommonResponse]
```

## REST API 작성 규칙

### API 인터페이스와 Controller

- `controller/XxxApi.java`에 메서드 시그니처와 Swagger 문서용 `@Tag`, `@Operation`, `@Parameter`, `@ApiResponse`를 선언합니다.
- `@RestController`를 붙인 `XxxController`가 `XxxApi`를 구현합니다. 예를 들어 `PartyController implements PartyApi`로 선언하고 구현 메서드에 `@Override`를 붙입니다.
- Controller는 요청 매핑, 입력값 검증, Service 호출, 성공 응답 포장만 담당합니다. DTO를 내부에 선언하거나 엔티티를 직접 변환하지 않습니다.
- 경로는 버전과 복수형 자원명을 사용합니다. 귀가팟 상세 조회 예시는 `GET /v1/parties/{partyId}`입니다. 페이지 번호는 1부터 시작하며 크기는 양수입니다.

### DTO와 Service

- 요청은 `domain/<도메인>/dto/request`, 응답은 `domain/<도메인>/dto/response`에 Java `record`로 정의합니다. 한 응답에서만 사용하는 하위 구조는 해당 DTO 안에 중첩할 수 있습니다.
- 필드 설명과 예시는 `@Schema`에 적습니다. Bean Validation 도입 후에는 요청 DTO에 제약 조건을 선언하고 Controller에서 `@Valid`로 검증합니다.
- 응답 필드 매핑은 응답 DTO의 정적 팩토리 `of(...)`에 둡니다. Service가 `PartyDetailResponse.of(party)`처럼 호출해 응답 DTO를 반환합니다. 엔티티를 HTTP 응답에 노출하지 않습니다.
- Service는 비즈니스 규칙과 권한을 검증합니다. 예를 들어 귀가팟 참여 시 중복 참여와 정원 초과를 확인하고, 동시 요청으로 정원이 초과되지 않는지 테스트합니다.
- `@Service`, `@RequiredArgsConstructor`와 `private final` 필드로 생성자 주입을 사용합니다. 조회 결과가 없을 때 예외를 던지는 메서드는 `findByIdOrThrow`처럼 동작을 이름에 드러냅니다.

### 공통 응답과 예외

- [CommonResponse](src/main/java/com/momo/server/global/dto/CommonResponse.java)의 필드는 `status`, `code`, `message`, `data`입니다. API 인터페이스와 구현체의 반환 타입을 일치시킵니다.
- 데이터가 있으면 `CommonResponse<T>`로 `CommonResponse.success(successCode, data)`를 반환합니다. 데이터가 없으면 `CommonResponse<Void>`로 `CommonResponse.success(successCode)`를 반환합니다. 현재 두 메서드 모두 본문의 `status`를 200으로 설정합니다.
- 도메인별 `XxxSuccessCode implements SuccessCode`와 `XxxErrorCode implements ErrorCode`는 enum으로 정의합니다. 성공 코드는 한국어 메시지, 오류 코드는 `HttpStatus`와 한국어 메시지를 제공합니다. 상수명은 `PARTY_FOUND`, `PARTY_NOT_FOUND`처럼 작성합니다.
- 비즈니스 예외는 `BusinessException`을 상속하고 기본 생성자에서 `super(PartyErrorCode.PARTY_NOT_FOUND)`처럼 오류 코드를 전달합니다.
- 실패 응답은 [GlobalExceptionHandler](src/main/java/com/momo/server/global/exception/GlobalExceptionHandler.java)에 맡깁니다. Controller나 Service에서 예외를 잡아 직접 응답을 만들지 않습니다.
- `BusinessException`은 코드에 지정된 HTTP 상태와 `CommonResponse.error(...)`로 처리합니다. `BindException`과 `MethodArgumentNotValidException`은 HTTP 400과 `CommonResponse.validationError(...)`로 처리합니다.

### 귀가팟 상세 조회 흐름 (구현 예시)

```mermaid
sequenceDiagram
    participant C as Client
    participant P as PartyController
    participant S as PartyService
    participant R as PartyRepository
    participant D as PartyDetailResponse
    participant H as GlobalExceptionHandler
    C->>P: GET /v1/parties/{partyId}
    P->>S: readParty(partyId)
    S->>R: findById(partyId)
    alt 귀가팟이 있는 경우
        R-->>S: Optional.of(party)
        S->>D: of(party)
        D-->>S: PartyDetailResponse
        S-->>P: PartyDetailResponse
        P-->>C: 200 CommonResponse.success(PARTY_FOUND, data)
    else 귀가팟이 없는 경우
        R-->>S: Optional.empty()
        S-->>P: PartyNotFoundException 전파
        P-->>H: Spring MVC 예외 처리
        H-->>C: 404 CommonResponse.error(PARTY_NOT_FOUND)
    end
```

## JPA 작성 규칙

- 스키마 변경은 [db/migration](src/main/resources/db/migration)에 새 버전의 SQL을 추가하고 엔티티 변경과 같은 PR에 포함합니다. 이미 적용한 마이그레이션은 수정하지 않습니다.
- 엔티티에는 `@Entity`, `@Table`, `@Getter`, `@NoArgsConstructor(access = AccessLevel.PROTECTED)`를 사용합니다. 필드는 `private`으로 두고 상태 변경은 의미가 드러나는 도메인 메서드로 제한합니다.
- PK 생성 전략은 기본적으로 `IDENTITY`를 사용합니다. PK가 FK이기도 하면 `@GeneratedValue`를 생략합니다. enum은 `@Enumerated(EnumType.STRING)`으로 저장하고 필수 컬럼에는 `nullable = false`를 지정합니다.
- FK를 ID 필드와 연관 객체에 이중 매핑할 때는 ID로만 씁니다. 연관 객체에는 `LAZY`와 `@JoinColumn(insertable = false, updatable = false)`를 적용합니다.
- 엔티티별로 `JpaRepository<Entity, Long>`을 확장합니다. 파생 쿼리를 우선하고 N+1 문제가 생기는 조회에는 필요에 따라 `join fetch`를 사용합니다.
- Service 메서드별로 `@Transactional`이 필요한지 판단합니다. 여러 변경을 함께 커밋하거나 롤백해야 할 때는 하나의 트랜잭션으로 묶습니다. 지연 로딩이 필요한 응답 DTO 변환은 트랜잭션 안에서 마칩니다.

## 새 API 추가 순서

1. 요청 경로, 입력값, 성공 응답, 실패 조건을 확인하고 해당 도메인의 `dto/request`, `dto/response`에 필요한 타입을 정의합니다.
2. `controller/XxxApi`에 API 시그니처와 Swagger 명세를 작성합니다.
3. 필요한 엔티티, Repository, 성공·오류 코드, 예외를 확인하고 부족한 부분만 추가합니다.
4. Service에서 검증과 비즈니스 로직을 구현하고 응답 DTO를 만듭니다.
5. `XxxController implements XxxApi`에서 Service를 호출하고 결과를 `CommonResponse`로 감쌉니다.
6. 정상·실패 경로를 테스트합니다. Swagger UI에서 HTTP 상태와 응답 본문을 확인하고 실행한 검증 결과를 PR에 기록합니다.

## Git과 PR

- 브랜치는 `{type}/#{issue-number}-{짧은-영문-이름}` 형식을 따릅니다. 예시는 `feat/#3-common-response`입니다.
- 커밋은 한국어로 `feat: 귀가팟 상세 조회 API 구현 - #10`처럼 작성합니다. 타입은 `feat`, `fix`, `refactor`, `docs`, `style`, `test`, `build`, `chore`, `ci`를 사용합니다.
- [이슈 템플릿](.github/ISSUE_TEMPLATE/issue.md)을 사용하고 제목에는 기능만 적습니다.
- 기본 브랜치인 `develop`에 직접 push하지 않습니다. `develop`에서 작업 브랜치를 만들고 PR 대상도 `develop`으로 지정합니다.
- PR 제목은 `[Feat/#10] 귀가팟 상세 조회 API 구현` 형식으로 작성합니다. 본문과 리뷰 우선순위(P1~P5)는 [PR 템플릿](.github/pull_request_template.md)을 따릅니다.
- PR은 기본적으로 바로 리뷰 가능한 상태(Ready for review)로 엽니다. 사용자가 명시적으로 요청한 경우에만 Draft로 엽니다.
- Draft를 포함한 모든 PR에 작성자 본인을 담당자(Assignee)로 지정합니다. 같은 저장소에서는 `Auto assign` 실행 후 담당자를 확인하고, 누락되면 직접 추가합니다. PR이 리뷰 가능한 상태이면 작성자를 제외한 팀원에게 리뷰를 요청합니다.

### PR에 Mermaid 추가하기

도메인 의존성, 요청 흐름, 테이블 관계, 외부 연동 또는 배포 구조가 바뀌면 PR의 **📝작업 내용** 아래에 `### 📊 다이어그램`을 추가합니다. 위 조회 예시처럼 코드 블록의 언어를 `mermaid`로 지정합니다. 단순 수정에는 생략합니다.

- 구성과 의존 관계에는 `flowchart`, 요청과 응답 순서에는 `sequenceDiagram`, 테이블 관계에는 `erDiagram`을 사용합니다.
- 한 그림은 한 가지 주제만 다룹니다. 노드가 15개를 넘으면 나눕니다. 구현 전인 요소에는 `(예정)`을 표시합니다.

### PR 머지 후 로컬 정리

PR이 `develop`에 머지된 것을 확인하면 별도 요청 없이 다음 순서로 진행합니다.

1. `git switch develop`으로 로컬 `develop` 브랜치로 돌아옵니다.
2. `git pull --ff-only origin develop`으로 최신 변경을 받습니다.
3. 해당 PR의 로컬 작업 브랜치가 `git branch --merged develop` 목록에 있으면 `git branch -d -- <작업-브랜치>`로 삭제합니다. `develop`과 다른 작업 브랜치는 유지합니다.
4. `git status --short --branch`로 현재 브랜치와 동기화 상태를 확인합니다.

전환이나 pull에 실패하거나 머지 여부가 불확실하면 작업 브랜치를 보존하고 이유를 알립니다. 로컬 변경을 버리거나 브랜치를 강제로 삭제하지 않습니다.

## 작업 시 주의사항

- `.env`, DB 접속 정보, API 키, 토큰을 커밋하거나 문서·로그에 남기지 않습니다. 테스트에서 운영 DB를 사용하지 않습니다.
- 요청 범위를 벗어난 리팩터링, 의존성 추가, 빈 패키지 생성은 하지 않습니다.
