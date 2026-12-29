CREATE TABLE collection_status (
    game_id BIGINT NOT NULL,
    source VARCHAR(24) NOT NULL,
    last_attempt_at DATETIME(6) NOT NULL,
    last_success_at DATETIME(6),
    consecutive_failures INT NOT NULL,
    added_count INT,
    PRIMARY KEY (game_id, source),
    CONSTRAINT fk_collection_game FOREIGN KEY (game_id) REFERENCES games(id)
);
