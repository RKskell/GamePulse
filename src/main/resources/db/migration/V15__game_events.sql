CREATE TABLE game_events (
    game_id BIGINT NOT NULL,
    event_key VARCHAR(64) NOT NULL,
    title VARCHAR(160) NOT NULL,
    source_url VARCHAR(512) NOT NULL,
    notice_date DATE NOT NULL,
    server_offset VARCHAR(6) NOT NULL,
    starts_at DATETIME(6),
    starts_on DATE,
    ends_at DATETIME(6),
    end_note VARCHAR(160),
    cancelled BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (game_id, event_key),
    CONSTRAINT fk_event_game FOREIGN KEY (game_id) REFERENCES games(id),
    CONSTRAINT ck_event_start CHECK ((starts_at IS NULL) <> (starts_on IS NULL)),
    CONSTRAINT ck_event_end CHECK ((ends_at IS NULL) <> (end_note IS NULL)),
    CONSTRAINT ck_event_range CHECK (ends_at IS NULL OR starts_at IS NULL OR starts_at < ends_at)
);

-- Manually verified Asia schedule. Exact times are UTC. A date without a time stays a server date.
INSERT INTO game_events (game_id, event_key, title, source_url, notice_date, server_offset,
                         starts_at, ends_at, end_note)
SELECT g.id, e.event_key, e.title, CONCAT(g.official_news_url, '/0740'), '2026-11-25', '+08:00',
       e.starts_at, e.ends_at, e.end_note
FROM games g CROSS JOIN (
    SELECT 'supply-1' AS event_key, '이성 보급 · 1차' AS title, '2026-12-08 20:00:00' AS starts_at,
           '2026-12-15 20:00:00' AS ends_at, CAST(NULL AS CHAR(50)) AS end_note
    UNION ALL SELECT 'supply-2', '이성 보급 · 2차', '2026-12-30 20:00:00', '2027-01-06 20:00:00', NULL
    UNION ALL SELECT 'tyranny', '이정표의 계시 · 폭정', '2026-12-02 04:00:00', '2026-12-22 20:00:00', NULL
    UNION ALL SELECT 'competition', '방흥! 경기 대회!', '2026-12-16 04:00:00', NULL, '버전 업데이트 점검 전'
    UNION ALL SELECT 'carrot', '행운의 당근의 별난 놀이', '2026-12-16 04:00:00', NULL, '버전 업데이트 점검 전'
    UNION ALL SELECT 'march', '행군 부대의 도착 보고', '2026-12-16 04:00:00', NULL, '버전 업데이트 점검 전'
) e WHERE g.app_store_id = 6752642477;

INSERT INTO game_events (game_id, event_key, title, source_url, notice_date, server_offset, starts_at, end_note)
SELECT id, 'gift-sorting', '선물 정리 미니게임', CONCAT(official_news_url, '/1318'), '2026-12-22',
       '+08:00', '2026-12-23 04:00:00', '버전 업데이트 점검 전'
FROM games WHERE app_store_id = 6752642477;

INSERT INTO game_events (game_id, event_key, title, source_url, notice_date, server_offset, starts_on, ends_at)
SELECT id, 'pale-end-registration', '창백의 종말 · 사전 예약 및 보상 수령', CONCAT(official_news_url, '/8984'),
       '2026-12-29', '+08:00', '2026-12-29', '2027-01-06 20:00:00'
FROM games WHERE app_store_id = 6752642477;
