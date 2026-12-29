package dev.gamepulse.repository;

import dev.gamepulse.dto.AppStoreVersion;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

import static dev.gamepulse.dto.AppStoreVersion.Origin.STORE_HISTORY;

@Repository
public class AppStoreHistoryRepository {
    private final JdbcTemplate jdbc;

    public AppStoreHistoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<AppStoreVersion> references(long appId) {
        return jdbc.query("""
                SELECT version_number, store_date FROM app_store_history WHERE app_store_id = ?
                """, (rs, i) -> new AppStoreVersion(rs.getString("version_number"), STORE_HISTORY,
                rs.getObject("store_date", LocalDate.class), null, null), appId);
    }
}
