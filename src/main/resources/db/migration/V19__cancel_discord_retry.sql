ALTER TABLE notification_deliveries ADD COLUMN retry_cancelled BOOLEAN NOT NULL DEFAULT FALSE;
