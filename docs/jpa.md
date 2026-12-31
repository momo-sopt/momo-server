# MOMO JPA 개발 안내

엔티티별로 `com.momo.server.domain.<엔티티명 소문자>` 아래에 `entity`와 `repository`를 둔다. 예를 들어 `PartyMembership`은 `partymembership.entity`, `PartyMembershipRepository`는 `partymembership.repository`에 있다. 회차별 이동 방향은 `party.entity.PartyDirection`을 공유한다.

## Flyway로 스키마 준비

`local`, `dev`, `prod` 모두 서버가 시작될 때 Flyway가 먼저 실행된다. 빈 스키마에는 [V1__init_schema.sql](../src/main/resources/db/migration/V1__init_schema.sql)이 업무 테이블 11개를 만든다. V2는 읽음 위치를 추가하고 [V3](../src/main/resources/db/migration/V3__update_member_profiles_and_party_creator.sql)는 프로필과 최초 개설자를 반영하고 자체 신고 테이블을 제거한다. V4는 공백으로만 된 닉네임을 차단하고 V5는 닉네임 양 끝의 공백도 차단한다. 최종 업무 테이블은 10개다. 다음 실행부터는 각 DB의 `flyway_schema_history`에 기록된 적용 이력을 확인하고 새 버전만 순서대로 실행한다. 이후 Hibernate가 `ddl-auto=validate`로 엔티티 매핑을 검증한다.

- **로컬 개발** PostgreSQL에 빈 `momo` DB를 만들고 [환경변수 예시](../.env.example)를 참고해 접속 정보를 설정한다. `./gradlew bootRun` 또는 Windows에서 `.\gradlew.bat bootRun`을 실행한다. 별도로 SQL을 실행할 필요가 없다.
- **개발·운영 서버** 개발 서버는 `SPRING_PROFILES_ACTIVE=dev`, 운영 서버는 `SPRING_PROFILES_ACTIVE=prod`로 실행한다. 두 프로필 모두 `.env`를 읽지 않는다. 각 서버에 서로 다른 DB의 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`를 주입한다. 마이그레이션은 각 DB에 독립적으로 적용되므로 배포 전에 연결 대상과 스키마 변경 권한을 확인한다.

### V3~V5 적용 전 확인

- **회원** · 일행 표시에는 회원의 닉네임과 프로필을 사용한다. 서버가 배정하는 닉네임은 중간 공백을 포함해 1~6자이며 앞뒤 공백과 중복을 허용하지 않는다. 잘못된 형식은 `InvalidNicknameException`으로 처리한다. HTTP 응답은 `400 INVALID_NICKNAME`이다. 신규 가입 시 서버가 디자인 이미지 개수 N을 `Member` 생성자에 전달한다. `profile_image_id`는 1~N 중 한 번만 무작위로 정하고 다른 회원과 중복을 허용한다. 기존 회원의 번호는 1로 채운다.
- **이력 보호** · 쓰기를 중단하고 DB를 백업한 뒤 아래 쿼리로 점검한다. 닉네임 제약 위반, 닉네임과 다른 참여 표시명, 자체 신고나 신고 요청 결과, 과거 자동 전환 이력이 있으면 V3는 변경을 중단한다. 원본을 보존한 뒤 처리 방침을 확정하고 재시도한다.

#### V3 최초 개설자 확인

V3는 팟을 나간 사람까지 포함해 `joined_at`, `id` 순으로 첫 참여자를 찾고 그 회원의 ID를 `creator_id`에 저장한다. 참여 이력이 전혀 없으면 V3가 중단되지만, 최초 개설자 이력만 유실되면 다음 참여자가 개설자로 기록될 수 있다.

```sql
SELECT p.id AS party_id, p.created_at, first_join.member_id AS creator_candidate_id,
       first_join.joined_at, first_join.joined_at - p.created_at AS join_delay
FROM parties p
LEFT JOIN LATERAL (
    SELECT pm.member_id, pm.joined_at
    FROM party_memberships pm
    WHERE pm.party_id = p.id
    ORDER BY pm.joined_at, pm.id
    LIMIT 1
) first_join ON true
WHERE first_join.joined_at IS NULL
   OR first_join.joined_at < p.created_at
   OR first_join.joined_at >= p.created_at + interval '1 minute'
ORDER BY join_delay DESC NULLS FIRST, p.id;
```

참여 이력이 없거나 첫 참여가 팟 생성보다 이르거나 1분 이상 늦은 팟을 조회한다. 1분은 점검용 예시이므로 실제 등록 지연에 맞춰 조정한다. 시간 차이만으로는 유실 여부를 확정할 수 없다. 의심되는 팟은 과거 백업이나 생성 로그와 대조해 최초 개설자를 확인한 뒤 V3를 적용한다.

#### V4 닉네임 확인

[V4](../src/main/resources/db/migration/V4__reject_invisible_nicknames.sql)는 Java 공백과 줄 바꿈 없는 공백(`U+00A0`), 제로 폭 공백(`U+200B`)만으로 구성된 닉네임을 거부한다. V4가 실패해도 이미 커밋된 V3는 유지되므로 V2에서 올릴 때도 V3 적용 전에 확인한다.

```sql
SELECT id FROM members
WHERE nickname !~ '[^\u0009-\u000D\u001C-\u0020\u00A0\u1680\u2000-\u2006\u2008-\u200B\u2028\u2029\u205F\u3000]';
```

조회된 회원이 있으면 원본을 보존하고 닉네임을 정정한 뒤 재시도한다. V3 적용 전이라면 해당 회원의 `party_memberships.display_name`과 닉네임이 일치하는지도 확인한다.

#### V5 닉네임 앞뒤 공백 확인

[V5](../src/main/resources/db/migration/V5__reject_nickname_edge_whitespace.sql)는 V4와 같은 공백 범위를 닉네임의 첫 글자와 마지막 글자에 적용한다. `작은 별`처럼 중간에 있는 공백은 유지한다. V2에서 업그레이드하는 경우 아래 점검도 V3 적용 전에 실행한다.

```sql
SELECT id FROM members
WHERE nickname = '' OR (left(nickname, 1) || right(nickname, 1))
    ~ '[\u0009-\u000D\u001C-\u0020\u00A0\u1680\u2000-\u2006\u2008-\u200B\u2028\u2029\u205F\u3000]';
```

앞뒤 공백을 일괄 제거하면 기존 회원과 닉네임이 겹칠 수 있다. V5는 위반 행이 있으면 원본을 유지하고 중단한다. 이미 커밋한 V3·V4는 유지된다. 조회된 회원별로 다른 회원과 중복되지 않는 닉네임을 확인하고, 정정 후 점검 결과가 0건일 때 재시도한다. V3 적용 전에는 일행 표시명도 함께 확인한다.

### V3 적용 후 복구

V3는 이전 서버가 사용하는 `reports` 테이블과 `party_memberships.display_name` 컬럼을 삭제한다. 이전 서버만 재배포하면 Hibernate 매핑 검증에 실패한다.

- **쓰기 재개 전** · 새 서버의 기동과 주요 조회를 확인한다. 이전 버전으로 돌아가야 하면 쓰기를 계속 차단한 채 적용 직전 백업을 복원하고 이전 서버의 기동과 조회를 확인한 뒤 쓰기를 재개한다.
- **쓰기 재개 후** · 적용 직전 백업을 그대로 복원하면 이후 변경분이 사라진다. 쓰기를 다시 중단하고 현재 DB를 별도로 백업한다. 최신 데이터를 유지한 채 V3와 호환되는 서버 수정이나 후속 마이그레이션을 적용하고, 재개 이후의 회원과 팟 변경 내역까지 확인한 뒤 쓰기를 재개한다.

### 이전에 JPA로 테이블을 만든 경우

Flyway 이력이 없는 기존 스키마에 테이블이 있으면 기본 설정으로는 시작이 중단된다. 빈 DB를 새로 준비할 수 있다면 기존 DB를 보존하고 새 DB에서 V1부터 실행한다.

데이터를 유지해야 한다면 먼저 백업하고 V1과 기존 테이블, 컬럼, 기본값, FK, CHECK, 부분 고유 인덱스를 대조한다. 팟 버전을 갱신하는 기존 트리거도 확인한다. 차이가 있으면 먼저 해소한다. Hibernate 검증만으로 모든 제약조건을 확인할 수는 없다.

**기존 스키마가 V1과 일치할 때만** 서버 실행 인자에 `--spring.flyway.baseline-on-migrate=true --spring.flyway.baseline-version=1`을 한 번 추가한다. Flyway는 V1을 이미 적용한 것으로 기록하고 V2 이후 파일이 있으면 이어서 실행한다. `flyway_schema_history`에서 버전 1의 `BASELINE` 기록을 확인한 뒤 옵션을 빼고 재시작한다. 공통 설정에는 이 옵션을 저장하지 않는다.

### 스키마를 변경하는 PR

1. [마이그레이션 폴더](../src/main/resources/db/migration)에 다음 버전의 SQL을 추가한다. 버전과 설명 사이에 밑줄 두 개를 쓴다.
2. 팀에서 이미 적용한 파일은 수정하지 않는다. 수정이 필요하면 새 버전으로 작성한다. 머지 전에 대상 브랜치와 버전 번호가 겹치지 않는지 확인한다.
3. 엔티티 변경과 SQL을 같은 PR에 포함한다. 빈 DB에서 전체 적용과 이전 버전에서의 업그레이드를 모두 확인한다.

## 채팅 읽음 위치

V2는 `party_memberships.last_read_message_id`를 nullable bigint로 추가한다. `last_read_at`은 서버 현재 시각이 아니라 마지막으로 읽은 메시지의 `sent_at`이다. 두 값은 메시지 정렬 기준인 (sent_at, id) 커서로 함께 사용한다. 메시지에 대한 FK 없이 스칼라 값으로 보관하므로 메시지를 정리해도 읽음 위치 자체는 유지된다.

읽음 API 구현 시 서비스에서 요청자의 참여 이력, 같은 방의 메시지인지, 참여 기간 및 접근 가능 여부를 검증한다. 이전 읽음 위치보다 앞선 요청은 무시하고 두 값을 한 번에 갱신한다. 동시 요청은 DB 조건부 UPDATE 또는 참여 이력 잠금으로 보호한다. 아직 읽지 않은 NULL 커서와 과거 참여 이력의 메시지는 구분한다. 읽음 처리만으로 팟 버전은 증가시키지 않는다.

## 팟 버전 관리

`Party.version`은 JPA `@Version`으로 관리한다. 팟 상세 조회(A09)에서 저장된 버전을 반환한다. 클라이언트가 보낸 값은 비교에만 사용한다.

| 변경 내용 | 같은 `@Transactional` 서비스 메서드에서 할 일 |
| --- | --- |
| A11 팟 생성과 팟장 등록 | 최초 개설자와 첫 팟장을 같은 회원으로 저장한다. 초기 버전은 0이다. |
| 팟 상태나 최초 만석 시각 등 `Party` 필드 변경 | JPA가 변경을 반영할 때 자동으로 증가시킨다. 명단도 함께 바뀌면 따로 증가시키지 않는다. 응답에 새 버전이 필요하면 먼저 `flush()`한다. |
| 참여·이탈·팟장 승계로 `PartyMembership`만 변경 | 검증 후 변경한 팟마다 `partyRepository.incrementVersionForRosterChange(party)`를 한 번 호출한다. 영속 상태의 팟에 `PESSIMISTIC_FORCE_INCREMENT`를 적용한다. |
| 단순 조회, 채팅 읽음 시각 변경, 같은 요청 재처리 | 버전을 올리지 않는다. |

`PartyRepository.findByIdForUpdate`로 팟을 먼저 잠그고 현재 명단을 조회한다. 잠금만으로 버전은 오르지 않는다. 권한·상태·기한을 확인한 뒤 팟 나가기(A14)와 출발 확정(A15)의 요청 버전을 비교한다. 불일치하면 변경 없이 각각 409 `LEAVE_RESULT_CHANGED`, 409 `ROSTER_CHANGED`를 반환한다. 시간 경과만으로 버전은 바뀌지 않으므로 나가기 결과도 다시 계산한다.

## API 구현 시 서비스에서 검증할 규칙

DB의 부분 고유 인덱스는 회차·방향별 중복 참여, 팟장 중복, 같은 팟의 중복 탑승을 막는다. 아래 규칙은 각 API를 구현할 때 서비스와 테스트에 추가한다.

- **A11~A14** 정원과 활성 팟의 팟장 1명을 보장한다. 마지막 한 자리의 동시 참여를 테스트한다. 승계 전에 기존 팟장의 소속 종료를 반영하되 `creator_id`는 유지한다. 다른 팟에 참여하려면 기존 팟을 직접 삭제하거나 나가야 한다.
- **A15** 현재 일행 중 팟장을 포함한 탑승자를 확정한다. 2명 이상이면 `COMPLETED`, 단독 출발이면 `FAILED / SOLO_DEPARTURE`로 기록한다. 팟 종료 시 활성 소속을 모두 종료하고 출발 확정 뒤에는 명단 변경과 확정 취소를 막는다.
- **A16·A17** 동행 완료는 `parties.ended_at`, 출발 미확인은 `departure_at`부터 7일만 전송과 재전송을 허용한다. 이후 종료 직전까지 남아 있던 일행은 대화를 계속 읽을 수 있다. 직접 이탈·미성사·삭제·공연 취소는 접근을 차단한다.
- **A10 지난 팟** 다른 일행과 참여 기간이 겹치고 출발 예정 시각부터 7일이 지나기 전이면 노션 신고 양식 버튼을 표시한다. 자체 신고 데이터는 저장하지 않는다.

## 테스트

기본 테스트는 `./gradlew test`로 실행한다. Windows에서는 `.\gradlew.bat test`를 사용한다. `MOMO_TEST_DB_PORT`를 설정하지 않으면 [PostgresMappingTest](../src/test/java/com/momo/server/PostgresMappingTest.java)는 건너뛴다.

1. 로컬 PostgreSQL에 테스트 전용 `momo_test` DB를 만든다. 빈 DB에는 테스트 시작 시 Flyway가 스키마를 생성한다.
2. 테스트 실행 환경에 `MOMO_TEST_DB_PORT`, `MOMO_TEST_DB_USERNAME`, `MOMO_TEST_DB_PASSWORD`를 설정한다.
3. `./gradlew test --rerun-tasks` 또는 Windows에서 `.\gradlew.bat test --rerun-tasks`를 실행한다.

통합 테스트는 V1~V5 적용 이력, 닉네임 공백 검증, 엔티티 저장·조회, 팟과 명단 변경 시 버전 증가, 이전 버전 저장 거부를 확인한다. 테스트 데이터는 롤백하지만 스키마와 마이그레이션 이력은 유지되며 시퀀스는 증가할 수 있다.
