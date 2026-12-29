package dev.gamepulse.repository;

import dev.gamepulse.domain.NewsCategory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Repository
public class NotificationPreferenceRepository {
    private final JdbcTemplate jdbc;

    public NotificationPreferenceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // No record inherits the default. An explicit empty selection means mute.
    public Optional<Set<NewsCategory>> find(long gameId) {
        return jdbc.queryForList("SELECT categories FROM game_notification_preferences WHERE game_id = ?",
                        String.class, gameId).stream().findFirst()
                .map(codes -> codes.isEmpty() ? Set.of() : Set.copyOf(NewsCategory.decode(codes)));
    }

    public void save(long gameId, Set<NewsCategory> categories) {
        String codes = categories.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
        jdbc.update("""
                INSERT INTO game_notification_preferences (game_id, categories) VALUES (?, ?)
                ON DUPLICATE KEY UPDATE categories = ?
                """, gameId, codes, codes);
    }

    public void reset(long gameId) {
        jdbc.update("DELETE FROM game_notification_preferences WHERE game_id = ?", gameId);
    }
}
