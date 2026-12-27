ALTER TABLE games ADD COLUMN app_store_id BIGINT UNIQUE;
ALTER TABLE games ADD COLUMN official_news_url VARCHAR(255);

INSERT INTO games (name, app_store_id, official_news_url) VALUES
    ('명일방주: 엔드필드', 6752642477, 'https://endfield.gryphline.com/ko-kr/news'),
    ('원신', 1517783697, 'https://genshin.hoyoverse.com/ko-kr/news'),
    ('붕괴: 스타레일', 1599719154, 'https://hsr.hoyoverse.com/ko-kr/news'),
    ('명조: 워더링 웨이브', 6475033368, 'https://wutheringwaves.kurogames.com/kr/main/news');

CREATE TABLE trailers (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    game_id BIGINT NOT NULL,
    video_id VARCHAR(11) NOT NULL UNIQUE,
    title VARCHAR(160) NOT NULL,
    category VARCHAR(20) NOT NULL,
    CONSTRAINT fk_trailer_game FOREIGN KEY (game_id) REFERENCES games(id)
);

-- Match by provider ID so existing local game IDs need not follow the seed order.
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, 'qZijew4BVvs', '정식 출시 PV · Back to Endfield', '출시' FROM games WHERE app_store_id = 6752642477;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, 'eYPJqHbbYZM', '4.8 버전 PV · 필름에서 온 여행객', '버전' FROM games WHERE app_store_id = 1599719154;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, '8PmfGC0FbYc', '7.0 버전 PV · 신이 사랑하지 않은 설국', '버전' FROM games WHERE app_store_id = 1517783697;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, '3DK6XYB7icE', '세계관 PV · TRANSCENDO', '세계관' FROM games WHERE app_store_id = 6475033368;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, 'nSE38xjMLqE', 'Counter-Strike 2 · 출시 트레일러', '출시' FROM games WHERE steam_app_id = 730;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, '-cSFPIwMEq4', 'Dota 2 · 게임스컴 트레일러', '시네마틱' FROM games WHERE steam_app_id = 570;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, 'u1oqfdh4xBY', 'PUBG · 시네마틱 트레일러', '시네마틱' FROM games WHERE steam_app_id = 578080;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, 'ot7uXNQskhs', 'Stardew Valley · 공식 트레일러', '게임플레이' FROM games WHERE steam_app_id = 413150;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, 'w7uOhFTrrq0', 'Terraria · 공식 트레일러', '게임플레이' FROM games WHERE steam_app_id = 105600;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, 'Uxu0wlEnRQg', '오퍼레이터 전투 시연 · 로시', '캐릭터' FROM games WHERE app_store_id = 6752642477;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, 'xsoOWzwV0-4', '공명자 화면 · 히유키', '캐릭터' FROM games WHERE app_store_id = 6475033368;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, 'C2ldwGojnjE', '1.0 버전 게임 플레이 트레일러', '게임플레이' FROM games WHERE app_store_id = 1517783697;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, 'JBi-5GEMWxY', '4.0 버전 PV · 만월, 신이 없는 시간', '버전' FROM games WHERE app_store_id = 1599719154;
INSERT INTO trailers (game_id, video_id, title, category)
SELECT id, 'cJTzpv-p7eo', '글로벌 출시일 공개 PV', '출시' FROM games WHERE app_store_id = 6752642477;
