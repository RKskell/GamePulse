package dev.gamepulse.repository;

import dev.gamepulse.domain.GameEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.List;
import java.util.Optional;

@Repository
public class EventRepository {
    private final JdbcTemplate jdbc;

    public EventRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Deadline(GameEvent event, String categories, Long deliveryId, String status,
                           int attempts, Instant nextAttempt) {}

    public List<Deadline> deadlines(Instant now, Instant until, String destination, boolean lock) {
        String sql = """
                SELECT e.*, g.name, p.categories, d.id AS delivery_id, d.status, d.attempt_count, d.next_attempt_at
                FROM game_events e JOIN games g ON g.id = e.game_id
                JOIN favorite_games f ON f.game_id = e.game_id
                LEFT JOIN game_notification_preferences p ON p.game_id = e.game_id
                LEFT JOIN notification_deliveries d ON d.event_game_id = e.game_id AND d.event_key = e.event_key
                    AND d.deadline_at = e.ends_at AND d.destination_key = ?
                WHERE e.cancelled = FALSE AND e.ends_at > ? AND e.ends_at <= ?
                ORDER BY e.ends_at, e.game_id, e.event_key
                """;
        return jdbc.query(sql + (lock ? " FOR UPDATE" : ""), (rs, row) ->
                new Deadline(read(rs, row), rs.getString("categories"), rs.getObject("delivery_id", Long.class),
                        rs.getString("status"), rs.getInt("attempt_count"), instant(rs, "next_attempt_at")),
                destination, utc(now), utc(until));
    }

    public List<GameEvent> inMonth(YearMonth month, Long gameId) {
        LocalDate first = month.atDay(1);
        LocalDate next = month.plusMonths(1).atDay(1);
        return jdbc.query("""
                SELECT e.*, g.name FROM game_events e JOIN games g ON g.id = e.game_id
                WHERE (? IS NULL OR g.id = ?)
                  AND (e.starts_at < ? OR e.starts_on < ?)
                  AND (e.ends_at > ? OR (e.ends_at IS NULL AND (e.starts_at >= ? OR e.starts_on >= ?)))
                """, EventRepository::read,
                gameId, gameId, utcMidnight(next), next, utcMidnight(first), utcMidnight(first), first);
    }

    public Optional<GameEvent> find(long gameId, String key) {
        return jdbc.query("""
                SELECT e.*, g.name FROM game_events e JOIN games g ON g.id = e.game_id
                WHERE e.game_id = ? AND e.event_key = ?
                """, EventRepository::read, gameId, key).stream().findFirst();
    }

    public boolean duplicate(GameEvent e) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM game_events
                WHERE game_id = ? AND event_key <> ? AND LOWER(title) = LOWER(?)
                  AND (starts_at = ? OR starts_on = ?)
                """, Long.class, e.gameId(), e.eventKey(), e.title(), utc(e.startsAt()), e.startsOn()) > 0;
    }

    public void insert(GameEvent e) {
        jdbc.update("""
                INSERT INTO game_events (game_id, event_key, title, source_url, notice_date, server_offset,
                                         starts_at, starts_on, ends_at, end_note)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, e.gameId(), e.eventKey(), e.title(), e.sourceUrl(), e.noticeDate(), e.serverOffset().getId(),
                utc(e.startsAt()), e.startsOn(), utc(e.endsAt()), e.endNote());
    }

    public boolean update(GameEvent e) {
        return jdbc.update("""
                UPDATE game_events SET title=?, source_url=?, notice_date=?, server_offset=?,
                    starts_at=?, starts_on=?, ends_at=?, end_note=?, revision=revision+1
                WHERE game_id=? AND event_key=? AND revision=?
                """, e.title(), e.sourceUrl(), e.noticeDate(), e.serverOffset().getId(),
                utc(e.startsAt()), e.startsOn(), utc(e.endsAt()), e.endNote(),
                e.gameId(), e.eventKey(), e.revision()) == 1;
    }

    public boolean changeCancellation(long gameId, String key, long revision, boolean cancelled) {
        return jdbc.update("""
                UPDATE game_events SET cancelled=?, revision=revision+1
                WHERE game_id=? AND event_key=? AND revision=? AND cancelled<>?
                """, cancelled, gameId, key, revision, cancelled) == 1;
    }

    private static GameEvent read(ResultSet rs, int row) throws SQLException {
        return new GameEvent(rs.getLong("game_id"), rs.getString("name"),
                rs.getString("event_key"), rs.getString("title"), rs.getString("source_url"),
                rs.getObject("notice_date", LocalDate.class), ZoneOffset.of(rs.getString("server_offset")),
                instant(rs, "starts_at"), rs.getObject("starts_on", LocalDate.class), instant(rs, "ends_at"),
                rs.getString("end_note"), rs.getBoolean("cancelled"), rs.getLong("revision"));
    }

    private static LocalDateTime utc(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static LocalDateTime utcMidnight(LocalDate date) {
        return date.atStartOfDay(GameEvent.SEOUL).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        var time = rs.getObject(column, LocalDateTime.class);
        return time == null ? null : time.toInstant(ZoneOffset.UTC);
    }
}
