CREATE TABLE concert_sync_status (
    year_month varchar(7) PRIMARY KEY,
    status varchar(16) NOT NULL CHECK (status IN ('IN_PROGRESS', 'FAILED', 'SUCCESS')),
    last_success_at timestamptz,
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- 기존 동기화는 월 단위 트랜잭션으로 저장했으므로 KOPIS 회차가 있는 달을 이전 성공으로 기록한다.
INSERT INTO concert_sync_status (year_month, status, last_success_at)
SELECT DISTINCT to_char(s.starts_at AT TIME ZONE 'Asia/Seoul', 'YYYY-MM'), 'SUCCESS', now()
FROM showtimes s JOIN concerts c ON c.id = s.concert_id
WHERE c.source_key LIKE 'KOPIS:%'
ON CONFLICT DO NOTHING;
