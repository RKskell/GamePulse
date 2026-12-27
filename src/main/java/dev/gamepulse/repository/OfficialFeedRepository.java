package dev.gamepulse.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Repository
public class OfficialFeedRepository {
    private final JdbcTemplate jdbc;

    public OfficialFeedRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Called under the same game lock and transaction as the news insert.
    public boolean recordSuccess(long gameId, String input, Instant at) {
        var now = LocalDateTime.ofInstant(at, ZoneOffset.UTC);
        var first = jdbc.queryForList("""
                SELECT first_seen_at FROM official_feed_state WHERE game_id = ? AND input_kind = ?
                """, LocalDateTime.class, gameId, input);
        if (first.isEmpty()) {
            jdbc.update("""
                    INSERT INTO official_feed_state(game_id, input_kind, first_seen_at, last_success_at)
                    VALUES (?, ?, ?, ?)
                    """, gameId, input, now, now);
            return false;
        }
        jdbc.update("UPDATE official_feed_state SET last_success_at = ? WHERE game_id = ? AND input_kind = ?",
                now, gameId, input);
        return true;
    }
}
