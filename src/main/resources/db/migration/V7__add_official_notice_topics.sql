ALTER TABLE news_items ADD COLUMN official_topics VARCHAR(80);

CREATE TABLE official_feed_state (
    game_id BIGINT NOT NULL,
    input_kind VARCHAR(16) NOT NULL,
    first_seen_at DATETIME(6) NOT NULL,
    last_success_at DATETIME(6) NOT NULL,
    PRIMARY KEY (game_id, input_kind),
    CONSTRAINT fk_official_feed_game FOREIGN KEY (game_id) REFERENCES games(id)
);
