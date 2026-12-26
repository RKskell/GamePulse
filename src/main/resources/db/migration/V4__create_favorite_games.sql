CREATE TABLE favorite_games (
    game_id BIGINT NOT NULL PRIMARY KEY,
    CONSTRAINT fk_favorite_game FOREIGN KEY (game_id) REFERENCES games(id)
);

CREATE INDEX idx_news_game_latest ON news_items (game_id, published_at, id);
