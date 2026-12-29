package dev.gamepulse;

import dev.gamepulse.dto.Announcement;
import dev.gamepulse.dto.AppStoreVersion;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.service.AppStoreHistoryService;
import dev.gamepulse.service.FavoriteService;
import dev.gamepulse.service.FeedService;
import dev.gamepulse.service.NewsBatchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${GAMEPULSE_TEST_DB_URL:jdbc:h2:mem:iosHistory;MODE=MySQL;DATABASE_TO_LOWER=TRUE}",
        "spring.datasource.username=${GAMEPULSE_TEST_DB_USERNAME:sa}",
        "spring.datasource.password=${GAMEPULSE_TEST_DB_PASSWORD:}",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class AppStoreHistoryIntegrationTest {
    @Autowired AppStoreHistoryService history;
    @Autowired NewsBatchService batches;
    @Autowired FavoriteService favorites;
    @Autowired FeedService feed;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @MockitoBean DiscordWebhookClient discord;

    private Announcement release(String version, String published) {
        return new Announcement("6752642477:" + version, "iOS 버전 " + version + " 업데이트",
                "https://apps.apple.com/kr/app/id6752642477", Instant.parse(published));
    }

    @Test
    void manualRecordsDoNotInitializeNotificationsOrInventReleaseTimes() throws Exception {
        var game = feed.games("엔드필드").getFirst();
        favorites.setFavorite(game.id(), true);
        when(discord.destinationKey()).thenReturn(Optional.of("mock"));
        var before = history.history(game);
        assertThat(before.observedCount()).isZero();
        assertThat(before.referenceOnlyCount()).isEqualTo(9);
        assertThat(before.versions()).allSatisfy(v -> {
            assertThat(v.origin()).isEqualTo(AppStoreVersion.Origin.STORE_HISTORY);
            assertThat(v.storeDate()).isNotNull();
            assertThat(v.collectedAt()).isNull();
            assertThat(v.publishedAt()).isNull();
        });
        assertThat(feed.search(game.id(), "", false, 0, 20).isEmpty()).isTrue();
        var current = release("1.7.2", "2026-11-24T22:15:50Z");
        assertThat(batches.storeAppStoreRelease(game.id(), current)).isOne();
        assertThat(batches.storeAppStoreRelease(game.id(), current)).isZero();
        var news = feed.search(game.id(), "", false, 0, 20).getContent().getFirst();
        var result = history.history(game).versions().getFirst();
        assertThat(result.publishedAt()).isEqualTo(news.publishedAt());
        assertThat(result.collectedAt()).isEqualTo(news.collectedAt());
        mvc.perform(get("/api/games/{id}/ios-versions", game.id())).andExpect(status().isOk())
                .andExpect(jsonPath("$.observedCount").value(1))
                .andExpect(jsonPath("$.referenceOnlyCount").value(8))
                .andExpect(jsonPath("$.versions.length()").value(9))
                .andExpect(jsonPath("$.versions[0].origin").value("LOOKUP"))
                .andExpect(jsonPath("$.versions[0].publishedAt").value(current.publishedAt().toString()))
                .andExpect(jsonPath("$.versions[1].storeDate").value("2026-10-14"));
        mvc.perform(get("/games/{id}", game.id())).andExpect(status().isOk())
                .andExpect(content().string(containsString("자동 수집 1건 · 수동 확인 8건")))
                .andExpect(content().string(containsString("2026.11.25 07:15 KST")))
                .andExpect(content().string(containsString("조회 사이에 출시된 버전은 빠질 수 있습니다.")));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class)).isZero();
    }

    @Test
    void confirmedIntermediateVersionIsShownButOnlyObservedUpgradeIsQueued() {
        var game = feed.games("엔드필드").getFirst();
        favorites.setFavorite(game.id(), true);
        when(discord.destinationKey()).thenReturn(Optional.of("mock"));
        batches.storeAppStoreRelease(game.id(), release("1.5.3", "2026-09-01T00:00:00Z"));
        batches.storeAppStoreRelease(game.id(), release("1.7.2", "2026-11-24T22:15:50Z"));
        assertThat(batches.storeAppStoreRelease(game.id(), release("1.6.3", "2026-10-14T12:00:00Z"))).isZero();
        var entries = history.history(game).versions();
        assertThat(entries).extracting(AppStoreVersion::version).startsWith("1.7.2", "1.6.3", "1.5.3");
        assertThat(entries.get(1).origin()).isEqualTo(AppStoreVersion.Origin.STORE_HISTORY);
        assertThat(feed.search(game.id(), "", false, 0, 20).getNumberOfElements()).isEqualTo(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class)).isOne();
        verify(discord, never()).send(any(), any(), any());
    }

    @Test
    void versionNumberJumpsAreNotUsedToInventMissingVersions() {
        var game = feed.games("엔드필드").getFirst();
        batches.storeAppStoreRelease(game.id(), release("1.7.9", "2026-12-01T00:00:00Z"));
        batches.storeAppStoreRelease(game.id(), release("1.7.12", "2026-12-01T05:00:00Z"));
        assertThat(history.history(game).versions()).extracting(AppStoreVersion::version)
                .startsWith("1.7.12", "1.7.9", "1.7.2").doesNotContain("1.7.10", "1.7.11");
    }

    @Test
    void statusExplainsLatestOnlyAndSteamHasNoStoreHistory() throws Exception {
        var cs = feed.games("Counter").getFirst();
        var endfield = feed.games("엔드필드").getFirst();
        mvc.perform(get("/collections")).andExpect(status().isOk())
                .andExpect(content().string(containsString("/games/" + endfield.id() + "#ios-versions")));
        mvc.perform(get("/api/collections"))
                .andExpect(jsonPath("$[?(@.source == 'APP_STORE_KR' && @.latestOnly == true)]",
                        org.hamcrest.Matchers.hasSize(4)))
                .andExpect(jsonPath("$[?(@.source == 'STEAM' && @.latestOnly == true)]").isEmpty());
        mvc.perform(get("/games/{id}", cs.id())).andExpect(content().string(not(containsString("iOS 버전 기록"))));
        mvc.perform(get("/api/games/{id}/ios-versions", cs.id())).andExpect(jsonPath("$.versions").isEmpty());
        mvc.perform(get("/api/games/999999/ios-versions")).andExpect(status().isNotFound());
        mvc.perform(get("/api/games/0/ios-versions")).andExpect(status().isBadRequest());
    }
}
