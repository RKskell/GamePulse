package dev.gamepulse.repository;

import dev.gamepulse.domain.GameEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.List;

@Repository
public class EventRepository {
    private final JdbcTemplate jdbc;

    public EventRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<GameEvent> inMonth(YearMonth month, Long gameId) {
        LocalDate first = month.atDay(1);
        LocalDate next = month.plusMonths(1).atDay(1);
        return jdbc.query("""
                SELECT e.*, g.name FROM game_events e JOIN games g ON g.id = e.game_id
                WHERE (? IS NULL OR g.id = ?)
                  AND (e.starts_at < ? OR e.starts_on < ?)
                  AND (e.ends_at > ? OR (e.ends_at IS NULL AND (e.starts_at >= ? OR e.starts_on >= ?)))
                """, (rs, row) -> new GameEvent(rs.getLong("game_id"), rs.getString("name"),
                rs.getString("event_key"), rs.getString("title"), rs.getString("source_url"),
                rs.getObject("notice_date", LocalDate.class), ZoneOffset.of(rs.getString("server_offset")),
                instant(rs, "starts_at"), rs.getObject("starts_on", LocalDate.class), instant(rs, "ends_at"),
                rs.getString("end_note"), rs.getBoolean("cancelled")),
                gameId, gameId, utcMidnight(next), next, utcMidnight(first), utcMidnight(first), first);
    }

    private static LocalDateTime utcMidnight(LocalDate date) {
        return date.atStartOfDay(GameEvent.SEOUL).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        var time = rs.getObject(column, LocalDateTime.class);
        return time == null ? null : time.toInstant(ZoneOffset.UTC);
    }
}
