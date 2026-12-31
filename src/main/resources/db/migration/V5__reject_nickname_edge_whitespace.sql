-- 기존 닉네임을 자동으로 잘라내면 다른 회원과 중복될 수 있어 검증만 한다.
ALTER TABLE members
    DROP CONSTRAINT ck_members_nickname,
    ADD CONSTRAINT ck_members_nickname CHECK (
        nickname <> '' AND (left(nickname, 1) || right(nickname, 1))
            !~ '[\u0009-\u000D\u001C-\u0020\u00A0\u1680\u2000-\u2006\u2008-\u200B\u2028\u2029\u205F\u3000]'
    );
