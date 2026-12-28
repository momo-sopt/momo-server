-- 기존 기록을 임의로 바꾸거나 지우지 않도록 검사부터 스키마 변경까지 한 트랜잭션으로 실행한다.
LOCK TABLE members, parties, party_memberships, reports, request_results IN ACCESS EXCLUSIVE MODE;

DO $$
BEGIN
    -- Java 21 String.isBlank()의 공백 범위를 사용해 기존 행과 신규 입력을 같은 제약으로 검사한다.
    ALTER TABLE members ADD CONSTRAINT ck_members_nickname
        CHECK (nickname ~ '[^\u0009-\u000D\u001C-\u0020\u1680\u2000-\u2006\u2008-\u200A\u2028\u2029\u205F\u3000]');
    IF EXISTS (SELECT FROM members WHERE char_length(nickname) > 6)
        OR EXISTS (SELECT FROM members GROUP BY nickname HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'V3: resolve long or duplicate nicknames before migration';
    END IF;
    IF EXISTS (
        SELECT FROM party_memberships pm JOIN members m ON m.id = pm.member_id
        WHERE pm.display_name <> m.nickname
    ) THEN
        RAISE EXCEPTION 'V3: review historical display names before dropping display_name';
    END IF;
    IF EXISTS (SELECT FROM reports) OR EXISTS (SELECT FROM request_results WHERE action = 'REPORT')
        OR EXISTS (SELECT FROM parties WHERE end_reason = 'SWITCHED') THEN
        RAISE EXCEPTION 'V3: review historical reports and party switches before migration';
    END IF;
EXCEPTION WHEN check_violation THEN
    RAISE EXCEPTION 'V3: resolve blank nicknames before migration';
END $$;

ALTER TABLE members
    ALTER COLUMN nickname TYPE varchar(6),
    ADD CONSTRAINT uq_members_nickname UNIQUE (nickname),
    ADD COLUMN profile_image_id smallint NOT NULL DEFAULT 1,
    ADD CONSTRAINT ck_members_profile_image CHECK (profile_image_id > 0);
-- 기존 회원에게만 1번을 부여한다. 신규 회원은 가입 시 선택한 이미지 번호가 필수다.
ALTER TABLE members ALTER COLUMN profile_image_id DROP DEFAULT;

ALTER TABLE parties ADD COLUMN creator_id bigint;
-- 승계된 현재 팟장이 아니라 팟 생성과 함께 등록한 첫 참여자를 보존한다.
UPDATE parties p SET creator_id = (
    SELECT pm.member_id FROM party_memberships pm
    WHERE pm.party_id = p.id
    ORDER BY pm.joined_at, pm.id
    LIMIT 1
);
ALTER TABLE parties
    ALTER COLUMN creator_id SET NOT NULL,
    ADD CONSTRAINT party_creator FOREIGN KEY (creator_id) REFERENCES members (id) ON DELETE RESTRICT;
CREATE INDEX parties_creator_id_idx ON parties (creator_id);
ALTER TABLE party_memberships DROP COLUMN display_name;

-- V1의 단일 컬럼 및 복합 CHECK는 PostgreSQL이 이름을 자동으로 지정했다.
DO $$
DECLARE
    check_name text;
BEGIN
    FOR check_name IN
        SELECT conname FROM pg_constraint
        WHERE conrelid = 'parties'::regclass AND contype = 'c'
          AND pg_get_constraintdef(oid) LIKE '%''SWITCHED''%'
    LOOP
        EXECUTE format('ALTER TABLE parties DROP CONSTRAINT %I', check_name);
    END LOOP;
END $$;

ALTER TABLE parties ADD CONSTRAINT ck_parties_end_reason CHECK (
    (status = 'FAILED' AND end_reason IS NOT NULL
        AND end_reason IN ('NO_COMPANION', 'LEFT_ALONE', 'SOLO_DEPARTURE'))
    OR (status = 'DELETED' AND end_reason IS NOT NULL AND end_reason = 'HOST_DELETED')
    OR (status NOT IN ('FAILED', 'DELETED') AND end_reason IS NULL)
);
ALTER TABLE request_results
    DROP CONSTRAINT request_results_action_check,
    ADD CONSTRAINT request_results_action_check CHECK (action IN ('JOIN', 'DEPARTURE'));
DROP TABLE reports;
