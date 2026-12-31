CREATE TABLE collection_incidents (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    game_id BIGINT NOT NULL,
    source VARCHAR(24) NOT NULL,
    first_failed_at DATETIME(6),
    last_failed_at DATETIME(6) NOT NULL,
    failure_count INT NOT NULL,
    recovered_at DATETIME(6),
    open_marker TINYINT DEFAULT 1,
    CONSTRAINT fk_incident_status FOREIGN KEY (game_id, source) REFERENCES collection_status(game_id, source),
    CONSTRAINT uq_incident_open UNIQUE (game_id, source, open_marker),
    CONSTRAINT ck_incident_marker CHECK (
        (recovered_at IS NULL AND open_marker IS NOT NULL AND open_marker = 1)
        OR (recovered_at IS NOT NULL AND open_marker IS NULL)
    ),
    CONSTRAINT ck_incident_count CHECK (failure_count > 0)
);

CREATE INDEX idx_incident_recovered ON collection_incidents (recovered_at);
CREATE INDEX idx_incident_latest ON collection_incidents (last_failed_at, id);

-- Only a single prior failure has a known first attempt.
INSERT INTO collection_incidents (game_id, source, first_failed_at, last_failed_at, failure_count)
SELECT game_id, source, CASE WHEN consecutive_failures = 1 THEN last_attempt_at END,
       last_attempt_at, consecutive_failures
FROM collection_status WHERE consecutive_failures > 0;
