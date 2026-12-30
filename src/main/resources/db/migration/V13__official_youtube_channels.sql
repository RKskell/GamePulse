ALTER TABLE games ADD COLUMN youtube_channel_id VARCHAR(24);

-- Korean channels, verified against the publishers of the curated videos.
UPDATE games SET youtube_channel_id = 'UCIf9gYpmmIJV7flBhUhuqYQ' WHERE app_store_id = 6752642477;
UPDATE games SET youtube_channel_id = 'UCH33CJMcI0XZUpIhWRHiUuw' WHERE app_store_id = 1599719154;
UPDATE games SET youtube_channel_id = 'UCcum1rCJ5GJeQ_xv0xrohqg' WHERE app_store_id = 1517783697;
UPDATE games SET youtube_channel_id = 'UCKuq0c-RXYaulECSuu5hFug' WHERE app_store_id = 6475033368;
