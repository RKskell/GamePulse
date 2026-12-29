-- Manually checked version numbers and calendar dates, separate from timestamped Lookup observations.
-- See https://apps.apple.com/kr/app/id{app_store_id} (Version History). This is a partial reference.
CREATE TABLE app_store_history (
    app_store_id BIGINT NOT NULL,
    version_number VARCHAR(48) NOT NULL,
    store_date DATE NOT NULL,
    PRIMARY KEY (app_store_id, version_number),
    CONSTRAINT fk_history_store FOREIGN KEY (app_store_id) REFERENCES games(app_store_id)
);

INSERT INTO app_store_history (app_store_id, version_number, store_date) VALUES
    (6752642477, '1.7.2', '2026-11-24'),
    (6752642477, '1.6.3', '2026-10-14'),
    (6752642477, '1.5.3', '2026-09-01'),
    (6752642477, '1.4.3', '2026-07-15'),
    (6752642477, '1.3.2', '2026-06-04'),
    (6752642477, '1.2.3', '2026-04-16'),
    (6752642477, '1.1.8', '2026-03-11'),
    (6752642477, '1.0.13', '2026-01-19'),
    (6752642477, '0.8.8', '2025-11-21'),
    (1517783697, '7.2.0', '2026-11-03'),
    (1517783697, '7.1.0', '2026-09-22'),
    (1517783697, '7.0.0', '2026-08-11'),
    (1517783697, '6.7.0', '2026-06-30'),
    (1517783697, '6.6.0', '2026-05-19'),
    (1599719154, '4.7.0', '2026-11-10'),
    (1599719154, '4.6.1', '2026-09-29'),
    (1599719154, '4.6.0', '2026-09-27'),
    (1599719154, '4.5.0', '2026-08-25'),
    (1599719154, '4.4.0', '2026-07-14'),
    (6475033368, '4.0.0', '2026-12-21'),
    (6475033368, '3.8.1', '2026-12-04'),
    (6475033368, '3.8.0', '2026-11-11'),
    (6475033368, '3.7.2', '2026-10-19'),
    (6475033368, '3.7.1', '2026-10-09');
