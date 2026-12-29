package dev.gamepulse;

import dev.gamepulse.dto.Announcement;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.external.SteamNewsClient;
import dev.gamepulse.service.FeedService;
import dev.gamepulse.service.NewsBatchService;
import dev.gamepulse.service.SteamCollectionService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("steam-live")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:steamLive;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false"
})
class SteamLiveRecoveryTest {
    @Autowired SteamNewsClient steam;
    @Autowired SteamCollectionService collector;
    @Autowired FeedService feed;
    @Autowired NewsBatchService batches;
    @Autowired JdbcTemplate db;
    @MockitoBean DiscordWebhookClient discord;

    @Test
    void compareRecoveredIdsWithASingleLivePage() {
        var reference = steam.fetchBefore(730, Instant.now().getEpochSecond() + 1);
        assertThat(reference).hasSizeGreaterThanOrEqualTo(27);
        var baseline = reference.get(25);
        assertThat(reference.get(26).publishedAt()).isBefore(baseline.publishedAt());
        long id = feed.games("Counter").getFirst().id();
        batches.storeSteam(id, List.of(baseline));
        assertThat(collector.collect(id, 730)).isEqualTo(25);
        assertThat(collector.collect(id, 730)).isZero();
        var stored = db.queryForList("SELECT external_id FROM news_items WHERE game_id = ?", String.class, id);
        assertThat(stored).containsExactlyInAnyOrderElementsOf(
                reference.subList(0, 26).stream().map(Announcement::externalId).toList());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class)).isZero();
        System.out.println("Steam CS2 recovery: 25 added, 26 IDs matched, 0 added on replay, 0 deliveries");
    }
}
