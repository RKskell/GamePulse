CREATE TABLE games (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    steam_app_id BIGINT UNIQUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
);

CREATE TABLE news_items (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    game_id BIGINT NOT NULL,
    source VARCHAR(32) NOT NULL,
    external_id VARCHAR(64) NOT NULL,
    title VARCHAR(512) NOT NULL,
    source_url VARCHAR(2048) NOT NULL,
    published_at DATETIME(6) NOT NULL,
    collected_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_news_game FOREIGN KEY (game_id) REFERENCES games(id),
    CONSTRAINT uq_news_external UNIQUE (game_id, source, external_id)
);

CREATE INDEX idx_news_latest ON news_items (published_at, id);
