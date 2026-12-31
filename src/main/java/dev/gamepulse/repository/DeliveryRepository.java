package dev.gamepulse.repository;

import dev.gamepulse.dto.Delivery;
import dev.gamepulse.dto.DeliveryView;
import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.domain.GameEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class DeliveryRepository {
    private static final Logger log = LoggerFactory.getLogger(DeliveryRepository.class);
    private final JdbcTemplate jdbc;

    public DeliveryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record QueueSummary(long scheduled, long sending, long failed, long unknown, Long oldestDueSeconds) {}

    public List<DeliveryView> history(Long gameId, DeliveryView.Status status, int limit, int offset) {
        String sql = """
                SELECT g.id AS game_id, g.name, COALESCE(n.title, e.title) AS title,
                       COALESCE(n.source_url, e.source_url) AS source_url, d.deadline_at,
                       COALESCE(n.collected_at, d.event_queued_at) AS collected_at, d.attempt_count,
                       d.attempted_at, d.sent_at, d.next_attempt_at,
                       CASE WHEN d.status = 'FAILED' AND d.next_attempt_at IS NOT NULL THEN 'RETRY'
                            ELSE d.status END AS display_status
                FROM notification_deliveries d
                LEFT JOIN news_items n ON n.id = d.news_item_id
                LEFT JOIN game_events e ON e.game_id = d.event_game_id AND e.event_key = d.event_key
                JOIN games g ON g.id = COALESCE(n.game_id, d.event_game_id)
                WHERE 1 = 1
                """;
        var args = new ArrayList<Object>();
        if (gameId != null) {
            sql += " AND g.id = ?";
            args.add(gameId);
        }
        if (status == DeliveryView.Status.RETRY) {
            sql += " AND d.status = 'FAILED' AND d.next_attempt_at IS NOT NULL";
        } else if (status != null) {
            sql += " AND d.status = ?";
            args.add(status.name());
            if (status == DeliveryView.Status.FAILED) sql += " AND d.next_attempt_at IS NULL";
        }
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql + " ORDER BY d.id DESC LIMIT ? OFFSET ?", (rs, row) ->
                new DeliveryView(rs.getLong("game_id"), rs.getString("name"), rs.getString("title"),
                        rs.getString("source_url"), DeliveryView.Status.valueOf(rs.getString("display_status")),
                        rs.getInt("attempt_count"), instant(rs, "collected_at"), instant(rs, "attempted_at"),
                        instant(rs, "sent_at"), instant(rs, "next_attempt_at"), instant(rs, "deadline_at")), args.toArray());
    }

    private static Instant instant(ResultSet row, String name) throws SQLException {
        var value = row.getObject(name, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    public QueueSummary summary(Instant now) {
        return jdbc.queryForObject("""
                SELECT COUNT(next_attempt_at) AS scheduled,
                       COUNT(CASE WHEN status = 'SENDING' THEN 1 END) AS sending,
                       COUNT(CASE WHEN status = 'FAILED' AND next_attempt_at IS NULL THEN 1 END) AS failed,
                       COUNT(CASE WHEN status = 'UNKNOWN' THEN 1 END) AS uncertain,
                       MIN(next_attempt_at) AS earliest
                FROM notification_deliveries
                """, (rs, row) -> {
            var earliest = rs.getObject("earliest", LocalDateTime.class);
            var current = utc(now);
            Long overdue = earliest == null || earliest.isAfter(current)
                    ? null : ChronoUnit.SECONDS.between(earliest, current);
            return new QueueSummary(rs.getLong("scheduled"), rs.getLong("sending"),
                    rs.getLong("failed"), rs.getLong("uncertain"), overdue);
        });
    }

    public void enqueue(long gameId, String source, String externalId, String destination, Instant now) {
        int rows = jdbc.update("""
                INSERT INTO notification_deliveries (news_item_id, destination_key, status, next_attempt_at)
                SELECT id, ?, 'PENDING', ? FROM news_items
                WHERE game_id = ? AND source = ? AND external_id = ?
                """, destination, utc(now), gameId, source, externalId);
        if (rows != 1) {
            throw new IllegalStateException("Expected one stored announcement");
        }
    }

    public void cancelForGame(long gameId) {
        jdbc.update("""
                UPDATE notification_deliveries
                SET retry_cancelled = TRUE, next_attempt_at = NULL,
                    status = CASE WHEN status = 'SENDING' THEN 'SENDING' ELSE 'CANCELLED' END
                WHERE (status = 'SENDING' OR (status IN ('PENDING','FAILED') AND next_attempt_at IS NOT NULL))
                  AND (event_game_id = ? OR news_item_id IN (SELECT id FROM news_items WHERE game_id = ?))
                """, gameId, gameId);
    }

    public boolean limited(String destination, Instant now) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM notification_deliveries WHERE destination_key = ? AND rate_limit_until > ?
                """, Long.class, destination, utc(now)) > 0;
    }

    public void cancelObsoleteDeadlines(String destination, Instant now) {
        jdbc.update("""
                UPDATE notification_deliveries d SET status = 'CANCELLED', next_attempt_at = NULL
                WHERE d.destination_key = ? AND d.event_game_id IS NOT NULL AND d.next_attempt_at IS NOT NULL
                  AND (d.deadline_at <= ? OR NOT EXISTS (
                    SELECT 1 FROM game_events e JOIN favorite_games f ON f.game_id = e.game_id
                    WHERE e.game_id = d.event_game_id AND e.event_key = d.event_key
                      AND e.cancelled = FALSE AND e.ends_at = d.deadline_at))
                """, destination, utc(now));
    }

    public long enqueueDeadline(GameEvent event, String destination, Instant now) {
        jdbc.update("""
                INSERT INTO notification_deliveries (event_game_id, event_key, deadline_at, event_queued_at,
                                                      destination_key, status, next_attempt_at)
                VALUES (?, ?, ?, ?, ?, 'PENDING', ?) ON DUPLICATE KEY UPDATE id = id
                """, event.gameId(), event.eventKey(), utc(event.endsAt()), utc(now), destination, utc(now));
        return jdbc.queryForObject("""
                SELECT id FROM notification_deliveries
                WHERE event_game_id = ? AND event_key = ? AND deadline_at = ? AND destination_key = ?
                """, Long.class, event.gameId(), event.eventKey(), utc(event.endsAt()), destination);
    }

    public void cancelRetry(long id) {
        jdbc.update("""
                UPDATE notification_deliveries SET status = 'CANCELLED', next_attempt_at = NULL
                WHERE id = ? AND status = 'FAILED' AND next_attempt_at IS NOT NULL
                """, id);
    }

    @Transactional
    public Optional<Delivery> claim(String destination, Instant now, int maxAttempts) {
        // An interrupted POST cannot safely be replayed after a process restart.
        int interrupted = jdbc.update("""
                UPDATE notification_deliveries SET status = 'UNKNOWN', last_error = 'WORKER_INTERRUPTED'
                WHERE destination_key = ? AND status = 'SENDING' AND attempted_at <= ?
                """, destination, utc(now.minusSeconds(120)));
        if (interrupted > 0) {
            log.warn("Marked {} interrupted Discord deliveries UNKNOWN", interrupted);
        }
        var candidates = jdbc.query("""
                SELECT d.id, d.attempt_count, g.name, n.title, n.source_url, n.official_topics
                FROM notification_deliveries d
                JOIN news_items n ON n.id = d.news_item_id
                JOIN games g ON g.id = n.game_id
                JOIN favorite_games f ON f.game_id = g.id
                WHERE d.destination_key = ? AND d.status IN ('PENDING','FAILED')
                  AND d.next_attempt_at <= ? AND d.attempt_count < ?
                  AND NOT EXISTS (
                    SELECT 1 FROM notification_deliveries r
                    WHERE r.destination_key = d.destination_key AND r.rate_limit_until > ?)
                ORDER BY d.next_attempt_at, d.id LIMIT 1
                """, (rs, row) -> new Delivery(rs.getLong("id"), rs.getInt("attempt_count") + 1,
                rs.getString("name"), NewsCategory.notificationTitle(rs.getString("official_topics"),
                rs.getString("title")), rs.getString("source_url")),
                destination, utc(now), maxAttempts, utc(now));
        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        return markSending(candidates.getFirst(), now);
    }

    public Optional<Delivery> markSending(Delivery target, Instant now) {
        int claimed = jdbc.update("""
                UPDATE notification_deliveries
                SET status = 'SENDING', attempted_at = ?, attempt_count = attempt_count + 1, next_attempt_at = NULL
                WHERE id = ? AND attempt_count = ? AND status IN ('PENDING','FAILED') AND next_attempt_at <= ?
                """, utc(now), target.id(), target.attempt() - 1, utc(now));
        return claimed == 1 ? Optional.of(target) : Optional.empty();
    }

    public void finish(Delivery delivery, String status, String error, Instant sentAt, Instant retryAt,
                       Instant rateLimitUntil) {
        // Unfollowing during the HTTP request cancels any future retry, not the observed outcome.
        int updated = jdbc.update("""
                UPDATE notification_deliveries
                SET status = CASE WHEN retry_cancelled AND ? THEN 'CANCELLED' ELSE ? END,
                    last_error = ?, sent_at = ?, next_attempt_at = CASE WHEN retry_cancelled THEN NULL ELSE ? END,
                    rate_limit_until = ?
                WHERE id = ? AND status = 'SENDING' AND attempt_count = ?
                """, retryAt != null, status, error, utc(sentAt), utc(retryAt), utc(rateLimitUntil),
                delivery.id(), delivery.attempt());
        if (updated != 1) {
            throw new IllegalStateException("Delivery was not in progress");
        }
    }

    private static LocalDateTime utc(Instant instant) {
        // Keep stored deadlines and query parameters at the same DATETIME(6) precision.
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
