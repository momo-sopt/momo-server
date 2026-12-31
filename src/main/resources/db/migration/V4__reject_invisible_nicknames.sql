-- 기존 닉네임도 검사하며, 공백과 NBSP, 제로 폭 공백만 있으면 변경을 중단한다.
ALTER TABLE members
    DROP CONSTRAINT ck_members_nickname,
    ADD CONSTRAINT ck_members_nickname
        CHECK (nickname ~ '[^\u0009-\u000D\u001C-\u0020\u00A0\u1680\u2000-\u2006\u2008-\u200B\u2028\u2029\u205F\u3000]');
