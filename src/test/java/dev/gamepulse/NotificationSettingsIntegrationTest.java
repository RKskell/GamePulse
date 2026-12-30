package dev.gamepulse;

import dev.gamepulse.dto.Announcement;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.external.DiscordWebhookClient.Result;
import dev.gamepulse.external.EndfieldFeed;
import dev.gamepulse.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static dev.gamepulse.domain.NewsCategory.*;
import static dev.gamepulse.external.DiscordWebhookClient.Outcome.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${GAMEPULSE_TEST_DB_URL:jdbc:h2:mem:notificationSettings;MODE=MySQL;DATABASE_TO_LOWER=TRUE}",
        "spring.datasource.username=${GAMEPULSE_TEST_DB_USERNAME:sa}",
        "spring.datasource.password=${GAMEPULSE_TEST_DB_PASSWORD:}",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false",
        "gamepulse.discord.event-reminders.enabled=false", "gamepulse.discord.event-reminders.hours=24",
        "gamepulse.discord.categories=UPDATE"
})
@AutoConfigureMockMvc
@Transactional
class NotificationSettingsIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-29T01:00:00Z");
    private static final String SETTINGS = "/settings/notifications";
    private static final String RESULTS = "/api/notifications/deliveries";
    @Autowired MockMvc mvc;
    @Autowired FeedService feed;
    @Autowired FavoriteService favorites;
    @Autowired NewsBatchService batches;
    @Autowired DeliveryService sender;
    @Autowired NotificationPreferences preferences;
    @Autowired JdbcTemplate db;
    @MockitoBean DiscordWebhookClient discord;
    @MockitoBean Clock clock;
    private long cs;
    private long dota;
    private long endfield;

    @BeforeEach
    void setup() {
        when(clock.instant()).thenReturn(NOW);
        when(discord.destinationKey()).thenReturn(Optional.of("private-destination"));
        cs = feed.games("Counter").getFirst().id();
        dota = feed.games("Dota").getFirst().id();
        endfield = feed.games("엔드필드").getFirst().id();
    }

    @Test
    void deadlineRequiresSeparateOptInEvenWithConnectedDestination() throws Exception {
        when(clock.instant()).thenReturn(Instant.parse("2027-01-06T19:00:00Z"));
        favorites.setFavorite(endfield, true);
        preferences.save(endfield, Set.of(EVENT));
        mvc.perform(get("/api/notifications/deadlines")).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.eligibleCount").value(2));
        sender.dispatchNext();
        verify(discord, never()).send(any(), any(), any());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class)).isZero();
    }

    private Announcement article(int id, String title) {
        return new Announcement(Integer.toString(id), title, "https://example.org/" + id, NOW);
    }

    private void save(long game, String... codes) throws Exception {
        var request = post(SETTINGS + "/{id}", game).param("action", "SAVE").header("Origin", "http://localhost");
        if (codes.length > 0) request.param("categories", codes);
        mvc.perform(request).andExpect(redirectedUrl(SETTINGS + "?gameId=" + game));
    }

    private int count() {
        return db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class);
    }

    @Test
    void overrideMuteAndResetOnlyAffectFutureNewsForOneGame() throws Exception {
        favorites.setFavorite(cs, true);
        favorites.setFavorite(dota, true);
        save(cs, "MAINTENANCE");
        assertThat(preferences.selection(dota).inherited()).isTrue();
        var baseline = List.of(article(1, "점검"));
        batches.storeSteam(cs, baseline);
        batches.storeSteam(dota, baseline);
        assertThat(count()).isZero();
        var next = List.of(article(2, "점검"), article(3, "Update"));
        batches.storeSteam(cs, next);
        batches.storeSteam(dota, next);
        assertThat(db.queryForList("""
                SELECT n.external_id FROM notification_deliveries d JOIN news_items n ON n.id = d.news_item_id
                ORDER BY d.id
                """, String.class)).containsExactly("2", "3");
        save(cs);
        assertThat(preferences.selection(cs).categories()).isEmpty();
        batches.storeSteam(cs, List.of(article(4, "점검"), article(5, "Update")));
        assertThat(count()).isEqualTo(2);
        mvc.perform(post(SETTINGS + "/{id}", cs).param("action", "RESET"))
                .andExpect(redirectedUrl(SETTINGS + "?gameId=" + cs));
        assertThat(preferences.selection(cs).categories()).containsExactly(UPDATE);
        assertThat(preferences.selection(cs).inherited()).isTrue();
        batches.storeSteam(cs, List.of(article(5, "Update"), article(6, "Patch")));
        assertThat(count()).isEqualTo(3);
        verify(discord, never()).send(any(), any(), any());
    }

    @Test
    void previewAndQueueAgreeForMultiTopicNoticeWithoutOptingIntoFavorites() throws Exception {
        save(endfield, "EVENT", "CHARACTER");
        var notice = new Announcement("0740", "신규 캐릭터 <공개>", EndfieldFeed.HOME + "/0740",
                NOW, List.of(CHARACTER, EVENT));
        batches.storeEndfield("LOCAL", List.of(notice));
        mvc.perform(get(SETTINGS).param("gameId", String.valueOf(endfield)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Discord 자동 발송 꺼짐")))
                .andExpect(content().string(containsString("관심 미등록")))
                .andExpect(content().string(containsString("신규 캐릭터 &lt;공개&gt;")))
                .andExpect(content().string(containsString("data-topics=\"CHARACTER,EVENT\"")))
                .andExpect(content().string(containsString("id=\"matches\">1</strong>")));
        assertThat(favorites.contains(endfield)).isFalse();
        assertThat(count()).isZero();
        favorites.setFavorite(endfield, true);
        var fresh = new Announcement("0741", "신규 캐릭터 이벤트", EndfieldFeed.HOME + "/0741", NOW, notice.topics());
        batches.storeEndfield("LOCAL", List.of(notice, fresh, fresh));
        batches.storeEndfield("LOCAL", List.of(fresh));
        assertThat(count()).isOne();
        favorites.setFavorite(endfield, false);
        assertThat(preferences.selection(endfield).categories()).isEqualTo(Set.of(EVENT, CHARACTER));
        mvc.perform(get(RESULTS).param("status", "CANCELLED")).andExpect(jsonPath("$.items.length()").value(1));
        verify(discord, never()).send(any(), any(), any());
    }

    @Test
    void resultsSeparateRetryFromFinalFailureAndNeverExposeInternalValues() throws Exception {
        favorites.setFavorite(cs, true);
        batches.storeSteam(cs, List.of());
        batches.storeSteam(cs, List.of(article(1, "Patch 1"), article(2, "Patch 2"), article(3, "Patch 3"),
                article(4, "Patch 4"), article(5, "Patch 5")));
        when(discord.send(any(), any(), any())).thenReturn(new Result(RETRY, "secret-error", 0),
                new Result(FAILED, "secret-error", 0), new Result(UNKNOWN, "secret-error", 0),
                new Result(SENT, null, 0));
        for (int i = 0; i < 4; i++) sender.dispatchNext();
        for (var state : List.of("RETRY", "FAILED", "UNKNOWN", "SENT", "PENDING")) {
            mvc.perform(get(RESULTS).param("status", state).param("gameId", Long.toString(cs)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.items[0].status").value(state))
                    .andExpect(content().string(not(containsString("private-destination"))))
                    .andExpect(content().string(not(containsString("secret-error"))));
        }
        mvc.perform(get(RESULTS + "?size=2&page=1")).andExpect(jsonPath("$.items[0].title").value("Patch 3"))
                .andExpect(jsonPath("$.hasNext").value(true));
        mvc.perform(get(RESULTS + "?gameId=" + dota)).andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get(SETTINGS + "/history")).andExpect(status().isOk())
                .andExpect(content().string(containsString("다음 시도 예정 2026.12.29 10:00")))
                .andExpect(content().string(containsString("발송 2026.12.29 10:00")))
                .andExpect(content().string(not(containsString("private-destination"))))
                .andExpect(content().string(not(containsString("secret-error"))));
        verify(discord, times(4)).send(any(), any(), any());
    }

    @Test
    void invalidOrForeignRequestsCannotChangeSettings() throws Exception {
        mvc.perform(post(SETTINGS + "/{id}", cs).param("action", "SAVE").header("Origin", "https://example.org"))
                .andExpect(status().isForbidden());
        mvc.perform(post(SETTINGS + "/{id}", cs).param("action", "SAVE").param("categories", "INVALID"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(SETTINGS + "/{id}", cs).param("action", "DELETE")).andExpect(status().isBadRequest());
        mvc.perform(post(SETTINGS + "/999999").param("action", "RESET")).andExpect(status().isNotFound());
        mvc.perform(get(SETTINGS + "?gameId=0")).andExpect(status().isBadRequest());
        mvc.perform(get(RESULTS + "?size=101")).andExpect(status().isBadRequest());
        mvc.perform(get(RESULTS + "?status=INVALID")).andExpect(status().isBadRequest());
        assertThat(preferences.selection(cs).inherited()).isTrue();
    }
}
