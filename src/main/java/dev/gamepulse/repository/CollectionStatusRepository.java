package dev.gamepulse.repository;

import dev.gamepulse.domain.CollectionSource;
import dev.gamepulse.dto.CollectionIncident;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class CollectionStatusRepository {
    private static final int RETENTION_DAYS = 30;
    public record Key(long gameId, CollectionSource source) {}
    public record Result(Instant attempt, Instant success, int failures, Integer added, boolean recoveryPending) {}

    private final JdbcTemplate jdbc;

    public CollectionStatusRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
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
        jdbc.update("""
                UPDATE collection_incidents SET recovered_at = ?, open_marker = NULL
                WHERE game_id = ? AND source = ? AND open_marker = 1
                """, success, gameId, source.name());
        jdbc.update("DELETE FROM collection_incidents WHERE recovered_at < ?", cutoff(finished));
    }

    @Transactional
    public void failure(long gameId, CollectionSource source, Instant started) {
        var attempt = LocalDateTime.ofInstant(started, ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO collection_status (game_id, source, last_attempt_at, consecutive_failures)
                VALUES (?, ?, ?, 1)
                ON DUPLICATE KEY UPDATE last_attempt_at = ?, consecutive_failures = consecutive_failures + 1,
                    added_count = NULL
                """, gameId, source.name(), attempt, attempt);
        jdbc.update("""
                INSERT INTO collection_incidents (game_id, source, first_failed_at, last_failed_at, failure_count)
                VALUES (?, ?, ?, ?, 1)
                ON DUPLICATE KEY UPDATE last_failed_at = ?, failure_count = failure_count + 1
                """, gameId, source.name(), attempt, attempt, attempt);
    }

    public List<CollectionIncident> history(Long gameId, CollectionSource source, CollectionIncident.State state,
                                            Instant now, int limit, int offset) {
        String sql = """
                SELECT i.*, g.name FROM collection_incidents i JOIN games g ON g.id = i.game_id
                WHERE (i.recovered_at IS NULL OR i.recovered_at >= ?)
                """;
        var args = new ArrayList<Object>();
        args.add(cutoff(now));
        if (gameId != null) {
            sql += " AND i.game_id = ?";
            args.add(gameId);
        }
        if (source != null) {
            sql += " AND i.source = ?";
            args.add(source.name());
        }
        if (state == CollectionIncident.State.OPEN) sql += " AND i.recovered_at IS NULL";
        if (state == CollectionIncident.State.RECOVERED) sql += " AND i.recovered_at IS NOT NULL";
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql + " ORDER BY i.last_failed_at DESC, i.id DESC LIMIT ? OFFSET ?", (rs, row) ->
                new CollectionIncident(rs.getLong("game_id"), rs.getString("name"),
                        CollectionSource.valueOf(rs.getString("source")),
                        instant(rs.getObject("first_failed_at", LocalDateTime.class)),
                        instant(rs.getObject("last_failed_at", LocalDateTime.class)), rs.getInt("failure_count"),
                        instant(rs.getObject("recovered_at", LocalDateTime.class))), args.toArray());
    }

    private static LocalDateTime cutoff(Instant now) {
        return LocalDateTime.ofInstant(now.minus(RETENTION_DAYS, ChronoUnit.DAYS), ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.MICROS);
    }

    private static Instant instant(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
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
            results.put(key, new Result(instant(rs.getObject("last_attempt_at", LocalDateTime.class)), instant(success),
                    rs.getInt("consecutive_failures"), rs.getObject("added_count", Integer.class),
                    rs.getBoolean("recovery_pending")));
        });
        return results;
    }
}
