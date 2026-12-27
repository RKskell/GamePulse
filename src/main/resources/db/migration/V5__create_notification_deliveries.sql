ALTER TABLE games ADD COLUMN steam_initialized BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE games SET steam_initialized = TRUE
WHERE EXISTS (SELECT 1 FROM news_items n WHERE n.game_id = games.id AND n.source = 'STEAM');

CREATE TABLE notification_deliveries (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    news_item_id BIGINT NOT NULL,
    destination_key VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6),
    rate_limit_until DATETIME(6),
    attempted_at DATETIME(6),
    sent_at DATETIME(6),
    last_error VARCHAR(64),
    CONSTRAINT fk_delivery_news FOREIGN KEY (news_item_id) REFERENCES news_items(id),
    CONSTRAINT uq_delivery_destination UNIQUE (news_item_id, destination_key),
    CONSTRAINT ck_delivery_status CHECK (status IN ('PENDING','SENDING','SENT','FAILED','UNKNOWN','CANCELLED'))
);

CREATE INDEX idx_delivery_due ON notification_deliveries (destination_key, status, next_attempt_at);
CREATE INDEX idx_delivery_limit ON notification_deliveries (destination_key, rate_limit_until);
