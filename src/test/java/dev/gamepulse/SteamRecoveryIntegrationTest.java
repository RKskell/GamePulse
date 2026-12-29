package dev.gamepulse;

import dev.gamepulse.dto.Announcement;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.external.SteamNewsClient;
import dev.gamepulse.service.FavoriteService;
import dev.gamepulse.service.FeedService;
import dev.gamepulse.service.NewsCollectionService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${GAMEPULSE_TEST_DB_URL:jdbc:h2:mem:recovery;MODE=MySQL;DATABASE_TO_LOWER=TRUE}",
        "spring.datasource.username=${GAMEPULSE_TEST_DB_USERNAME:sa}",
        "spring.datasource.password=${GAMEPULSE_TEST_DB_PASSWORD:}",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class SteamRecoveryIntegrationTest {
    private static final long BASE = 1700000000L;
    @MockitoBean SteamNewsClient steam;
    @MockitoBean DiscordWebhookClient discord;
    @Autowired NewsCollectionService collector;
    @Autowired FeedService feed;
    @Autowired FavoriteService favorites;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entities;
    @Autowired MockMvc mvc;
    private long gameId;

    @BeforeEach
    void setup() {
        when(discord.destinationKey()).thenReturn(Optional.of("mock"));
        gameId = feed.games("Counter").getFirst().id();
        favorites.setFavorite(gameId, true);
    }

    private Announcement item(int id, int second) {
        return new Announcement(Integer.toString(id), "Update " + id, "https://example.org/" + id,
                Instant.ofEpochSecond(BASE + second));
    }

    private List<Announcement> page(int newest, int size) {
        return IntStream.range(0, size).mapToObj(i -> item(newest - i, newest - i)).toList();
    }

    private void collect() {
        collector.collect();
        entities.flush();
        entities.clear();
    }

    private void counts(int news, int queued) {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM news_items WHERE game_id = ?", Integer.class, gameId))
                .isEqualTo(news);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class)).isEqualTo(queued);
    }

    @Test
    void recoversTwentyFiveWithOverlapAndDoesNotImportPreBaselineHistory() {
        when(steam.fetch(730)).thenReturn(page(100, 20)).thenReturn(page(125, 20));
        when(steam.fetchBefore(730, BASE + 107)).thenReturn(page(106, 50));
        collect();
        counts(20, 0);
        verify(steam, never()).fetchBefore(anyLong(), anyLong());
        collect();
        counts(45, 25);
        assertThat(jdbc.queryForObject("SELECT added_count FROM collection_status WHERE game_id = ? AND source = 'STEAM'",
                Integer.class, gameId)).isEqualTo(25);
        collect();
        counts(45, 25);
        verify(steam, times(1)).fetchBefore(730, BASE + 107);
    }

    @Test
    void keepsDistinctGidsAtThePageBoundaryAndAtThePreviousLatestSecond() {
        when(steam.fetch(730)).thenReturn(page(100, 1)).thenReturn(page(125, 20));
        when(steam.fetchBefore(730, BASE + 107)).thenReturn(List.of(item(106, 106), item(105, 106),
                item(104, 100), item(100, 100), item(99, 99)));
        collect();
        collect();
        counts(23, 22);
    }

    @Test
    void failedFollowUpLeavesBaselineUntouchedForRetryAndOtherGamesStillRun() {
        when(steam.fetch(730)).thenReturn(page(100, 1)).thenReturn(page(125, 20));
        when(steam.fetch(570)).thenReturn(List.of(item(1, 1))).thenReturn(page(2, 2));
        when(steam.fetchBefore(730, BASE + 107)).thenThrow(new ResourceAccessException("timeout"))
                .thenReturn(page(106, 8));
        collect();
        collect();
        counts(1, 0);
        assertThat(jdbc.queryForObject("SELECT consecutive_failures FROM collection_status WHERE game_id = ?",
                Integer.class, gameId)).isOne();
        assertThat(feed.search(feed.games("Dota").getFirst().id(), "", false, 0, 20).getNumberOfElements()).isEqualTo(2);
        collect();
        counts(26, 25);
    }

    @Test
    void stopsAtRequestBudgetAndResumesAlongsideFreshNews() throws Exception {
        when(steam.fetch(730)).thenReturn(page(100, 1)).thenReturn(page(350, 20)).thenReturn(page(351, 20));
        when(steam.fetchBefore(eq(730L), anyLong())).thenAnswer(call ->
                page((int) ((long) call.getArgument(1) - BASE - 1), 50));
        collect();
        collect();
        verify(steam, times(4)).fetchBefore(eq(730L), anyLong());
        counts(217, 216);
        mvc.perform(get("/api/collections")).andExpect(jsonPath("$[0].recoveryPending").value(true));
        mvc.perform(get("/collections")).andExpect(status().isOk())
                .andExpect(content().string(containsString("복구 중 · 누락 가능")));
        collect();
        verify(steam).fetchBefore(730, BASE + 136);
        counts(252, 251);
        mvc.perform(get("/api/collections")).andExpect(jsonPath("$[0].recoveryPending").value(false));
    }

    @Test
    void unchangedHeadWithEqualTimestampsDoesNotResetTheSavedPosition() {
        var tied = IntStream.range(0, 20).mapToObj(i -> item(350 + i, 350)).toList();
        when(steam.fetch(730)).thenReturn(page(100, 1)).thenReturn(tied);
        when(steam.fetchBefore(eq(730L), anyLong())).thenAnswer(call -> {
            int newest = (int) ((long) call.getArgument(1) - BASE - 1);
            if (newest == 350) {
                return java.util.stream.Stream.concat(tied.stream(), page(349, 30).stream()).toList();
            }
            return page(newest, 50);
        });
        collect();
        collect();
        collect();
        verify(steam, times(1)).fetchBefore(730, BASE + 351);
        counts(270, 269);
    }

    @Test
    void aFullSecondOfTiedPostsDoesNotLoopOrSilentlyAdvance() throws Exception {
        var tied = IntStream.range(0, 50).mapToObj(i -> item(200 + i, 101)).toList();
        when(steam.fetch(730)).thenReturn(page(100, 1)).thenReturn(tied.subList(0, 20));
        when(steam.fetchBefore(730, BASE + 102)).thenReturn(tied);
        collect();
        collect();
        verify(steam, times(1)).fetchBefore(730, BASE + 102);
        counts(51, 50);
        mvc.perform(get("/api/collections")).andExpect(jsonPath("$[0].recoveryPending").value(true));
    }
}
