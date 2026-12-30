package dev.gamepulse.repository;

import dev.gamepulse.dto.Trailer;
import dev.gamepulse.dto.YouTubeChannel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class TrailerRepository {
    private final JdbcTemplate jdbc;

    public TrailerRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<YouTubeChannel> channels() {
        return jdbc.query("""
                SELECT id, name, youtube_channel_id FROM games
                WHERE youtube_channel_id IS NOT NULL ORDER BY id
                """, (rs, row) -> new YouTubeChannel(rs.getLong("id"), rs.getString("name"),
                rs.getString("youtube_channel_id")));
    }

    public List<Trailer> curated() {
        return jdbc.query("""
                SELECT g.id, g.name, t.video_id, t.title, t.category
                FROM trailers t JOIN games g ON g.id = t.game_id
                ORDER BY t.id
                """, (rs, row) -> new Trailer(rs.getLong("id"), rs.getString("name"),
                rs.getString("video_id"), rs.getString("title"), rs.getString("category"), null));
    }
}
