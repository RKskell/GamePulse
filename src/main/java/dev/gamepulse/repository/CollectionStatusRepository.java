package dev.gamepulse.repository;

import dev.gamepulse.domain.CollectionSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

@Repository
public class CollectionStatusRepository {
    public record Key(long gameId, CollectionSource source) {}
    public record Result(Instant attempt, Instant success, int failures, Integer added, boolean recoveryPending) {}

    private final JdbcTemplate jdbc;

    public CollectionStatusRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void success(long gameId, CollectionSource source, Instant started, Instant finished, int added) {
        var attempt = LocalDateTime.ofInstant(started, ZoneOffset.UTC);
        var success = LocalDateTime.ofInstant(finished, ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO collection_status
                    (game_id, source, last_attempt_at, last_success_at, consecutive_failures, added_count)
                VALUES (?, ?, ?, ?, 0, ?)
                ON DUPLICATE KEY UPDATE last_attempt_at = ?, last_success_at = ?, consecutive_failures = 0,
                    added_count = ?
                """, gameId, source.name(), attempt, success, added, attempt, success, added);
    }

    public void failure(long gameId, CollectionSource source, Instant started) {
        var attempt = LocalDateTime.ofInstant(started, ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO collection_status (game_id, source, last_attempt_at, consecutive_failures)
                VALUES (?, ?, ?, 1)
                ON DUPLICATE KEY UPDATE last_attempt_at = ?, consecutive_failures = consecutive_failures + 1,
                    added_count = NULL
                """, gameId, source.name(), attempt, attempt);
    }

    public Map<Key, Result> findAll() {
        var results = new HashMap<Key, Result>();
        jdbc.query("""
                SELECT s.game_id, s.source, s.last_attempt_at, s.last_success_at, s.consecutive_failures, s.added_count,
                       (s.source = 'STEAM' AND g.steam_recovery_before IS NOT NULL) AS recovery_pending
                FROM collection_status s JOIN games g ON g.id = s.game_id
                """, rs -> {
            var key = new Key(rs.getLong("game_id"), CollectionSource.valueOf(rs.getString("source")));
            var success = rs.getObject("last_success_at", LocalDateTime.class);
            results.put(key, new Result(rs.getObject("last_attempt_at", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                    success == null ? null : success.toInstant(ZoneOffset.UTC),
                    rs.getInt("consecutive_failures"), rs.getObject("added_count", Integer.class),
                    rs.getBoolean("recovery_pending")));
        });
        return results;
    }
}
