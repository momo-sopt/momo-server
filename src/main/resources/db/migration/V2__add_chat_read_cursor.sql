-- 마지막으로 확인한 메시지의 ID를 참여 이력마다 기록한다.
ALTER TABLE party_memberships ADD COLUMN last_read_message_id bigint;
