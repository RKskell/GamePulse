CREATE TABLE game_notification_preferences (
    game_id BIGINT NOT NULL PRIMARY KEY,
    categories VARCHAR(80) NOT NULL,
    CONSTRAINT fk_notification_preferences_game FOREIGN KEY (game_id) REFERENCES games(id)
);
