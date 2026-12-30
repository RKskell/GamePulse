ALTER TABLE notification_deliveries MODIFY COLUMN news_item_id BIGINT NULL;
ALTER TABLE notification_deliveries ADD COLUMN event_game_id BIGINT;
ALTER TABLE notification_deliveries ADD COLUMN event_key VARCHAR(64);
ALTER TABLE notification_deliveries ADD COLUMN deadline_at DATETIME(6);
ALTER TABLE notification_deliveries ADD COLUMN event_queued_at DATETIME(6);
ALTER TABLE notification_deliveries ADD CONSTRAINT fk_delivery_event
    FOREIGN KEY (event_game_id, event_key) REFERENCES game_events(game_id, event_key);
ALTER TABLE notification_deliveries ADD CONSTRAINT uq_delivery_deadline
    UNIQUE (event_game_id, event_key, deadline_at, destination_key);
ALTER TABLE notification_deliveries ADD CONSTRAINT ck_delivery_source CHECK (
    (news_item_id IS NOT NULL AND event_game_id IS NULL AND event_key IS NULL
        AND deadline_at IS NULL AND event_queued_at IS NULL)
    OR (news_item_id IS NULL AND event_game_id IS NOT NULL AND event_key IS NOT NULL
        AND deadline_at IS NOT NULL AND event_queued_at IS NOT NULL)
);
CREATE INDEX idx_event_deadline ON game_events (cancelled, ends_at);
