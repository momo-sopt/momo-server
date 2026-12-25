# MOMO JPA 개발 안내

엔티티별로 `com.momo.server.domain.<엔티티명 소문자>` 아래에 `entity`와 `repository`를 둔다. 예를 들어 `PartyMembership`은 `partymembership.entity`, `PartyMembershipRepository`는 `partymembership.repository`에 있다. 회차별 이동 방향은 `party.entity.PartyDirection`을 공유한다.

## 스키마 준비

- **로컬 개발** PostgreSQL에 `momo`를 만들고 [환경변수 예시](../.env.example)를 참고해 로컬 접속 정보를 설정한다. `./gradlew bootRun` 또는 Windows에서 `.\gradlew.bat bootRun`을 실행하면 기본 `local` 프로필의 `ddl-auto=update`가 테이블과 인덱스를 생성한다.
- **운영 배포** `prod` 프로필은 `ddl-auto=validate`로 기존 스키마를 검증한다. 배포 전에 스키마를 준비한다. 팟 버전을 갱신하는 DB 트리거가 남아 있다면 JPA로 전환하기 전에 제거한다.

## 팟 버전 관리

`Party.version`은 JPA `@Version`으로 관리한다. 팟 상세 조회(A09)에서 저장된 버전을 반환한다. 클라이언트가 보낸 값은 비교에만 사용한다.

| 변경 내용 | 같은 `@Transactional` 서비스 메서드에서 할 일 |
| --- | --- |
| A11 팟 생성과 팟장 등록 | 함께 저장한다. 초기 버전은 0이다. |
| 팟 상태나 최초 만석 시각 등 `Party` 필드 변경 | JPA가 변경을 반영할 때 자동으로 증가시킨다. 명단도 함께 바뀌면 따로 증가시키지 않는다. 응답에 새 버전이 필요하면 먼저 `flush()`한다. |
| 참여·이탈·팟장 승계로 `PartyMembership`만 변경 | 검증 후 변경한 팟마다 `partyRepository.incrementVersionForRosterChange(party)`를 한 번 호출한다. 영속 상태의 팟에 `PESSIMISTIC_FORCE_INCREMENT`를 적용한다. |
| 단순 조회, 채팅 읽음 시각 변경, 같은 요청 재처리 | 버전을 올리지 않는다. |

`PartyRepository.findByIdForUpdate`로 팟을 먼저 잠그고 현재 명단을 조회한다. 잠금만으로 버전은 오르지 않는다. 전환 시 두 팟을 ID 오름차순으로 잠근다. 권한·상태·기한을 확인한 뒤 팟 나가기(A14)와 출발 확정(A15)의 요청 버전을 비교한다. 불일치하면 변경 없이 각각 409 `LEAVE_RESULT_CHANGED`, 409 `ROSTER_CHANGED`를 반환한다. 시간 경과만으로 버전은 바뀌지 않으므로 나가기 결과도 다시 계산한다.

## API 구현 시 서비스에서 검증할 규칙

DB의 부분 고유 인덱스는 회차·방향별 중복 참여, 팟장 중복, 같은 팟의 중복 탑승을 막는다. 아래 규칙은 각 API를 구현할 때 서비스와 테스트에 추가한다.

- **A11~A14** 정원과 활성 팟의 팟장 1명을 보장한다. 마지막 한 자리의 동시 참여를 테스트한다. 팟장 승계나 팟 전환은 기존 소속 종료를 먼저 DB에 반영해 중복을 피한다.
- **A15** 현재 일행 중 팟장을 포함한 탑승자를 확정한다. 2명 이상이면 `COMPLETED`, 단독 출발이면 `FAILED / SOLO_DEPARTURE`로 기록한다. 팟 종료 시 활성 소속을 모두 종료하고 출발 확정 뒤에는 명단 변경과 확정 취소를 막는다.
- **신고 대상 조회(A18)와 신고 접수(A19)** 재참여 이력까지 포함해 같은 팟에서 참여 기간이 겹치는지 확인한다. 신고 접수 시에도 자격과 출발 시각부터 7일이 지나지 않았는지 다시 검증한다.

## 테스트

기본 테스트는 `./gradlew test`로 실행한다. Windows에서는 `.\gradlew.bat test`를 사용한다. `MOMO_TEST_DB_PORT`를 설정하지 않으면 [PostgresMappingTest](../src/test/java/com/momo/server/PostgresMappingTest.java)는 건너뛴다.

통합 테스트는 `ddl-auto=validate`를 사용하므로 로컬 PostgreSQL에 테스트용 테이블을 먼저 만든다.

1. 빈 `momo_test` DB를 만든다. 서버 실행 시에만 `SPRING_DATASOURCE_URL`을 이 DB의 로컬 JDBC URL로 지정하고 `local` 프로필로 한 번 실행한다. 테이블이 생성되면 서버를 종료한다.
2. 테스트 실행 환경에 `MOMO_TEST_DB_PORT`, `MOMO_TEST_DB_USERNAME`, `MOMO_TEST_DB_PASSWORD`를 설정한다.
3. `./gradlew test --rerun-tasks` 또는 Windows에서 `.\gradlew.bat test --rerun-tasks`를 실행한다.

통합 테스트는 엔티티 저장·조회, 팟과 명단 변경 시 버전 증가, 이전 버전 저장 거부를 확인한다. 테스트 데이터는 롤백하며 시퀀스는 증가할 수 있다.
