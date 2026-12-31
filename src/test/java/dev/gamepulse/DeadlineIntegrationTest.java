package dev.gamepulse;

import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.external.DiscordWebhookClient.Result;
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
import java.util.Optional;
import java.util.Set;

import static dev.gamepulse.external.DiscordWebhookClient.Outcome.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${GAMEPULSE_TEST_DB_URL:jdbc:h2:mem:deadlines;MODE=MySQL;DATABASE_TO_LOWER=TRUE}",
        "spring.datasource.username=${GAMEPULSE_TEST_DB_USERNAME:sa}",
        "spring.datasource.password=${GAMEPULSE_TEST_DB_PASSWORD:}",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false", "gamepulse.discord.categories=EVENT",
        "gamepulse.discord.event-reminders.enabled=true", "gamepulse.discord.event-reminders.hours=24"
})
@AutoConfigureMockMvc
@Transactional
class DeadlineIntegrationTest {
    private static final String API = "/api/notifications/deadlines";
    private static final Instant END = Instant.parse("2027-01-06T20:00:00Z");
    private static final Instant NOW = END.minusSeconds(86400);
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired DeadlineService deadlines;
    @Autowired DeliveryService sender;
    @Autowired FavoriteService favorites;
    @Autowired EventEditor editor;
    @Autowired NotificationPreferences preferences;
    @Autowired FeedService feed;
    @MockitoBean DiscordWebhookClient discord;
    @MockitoBean Clock clock;
    private long game;

    @BeforeEach
    void setup() {
        game = feed.games("엔드필드").getFirst().id();
        when(clock.instant()).thenReturn(NOW);
        when(discord.destinationKey()).thenReturn(Optional.of("private-destination"));
        when(discord.send(anyString(), anyString(), anyString())).thenReturn(new Result(SENT, null, 0));
        favorites.setFavorite(game, true);
    }

    @Test
    void previewIsReadOnlyAndWindowDoesNotChangeSettings() throws Exception {
        mvc.perform(get(API).param("hours", "23")).andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibleCount").value(0))
                .andExpect(jsonPath("$.items[0].reason").value("알림 시점 전"))
                .andExpect(content().string(not(containsString("private-destination"))));
        mvc.perform(get(API)).andExpect(status().isOk()).andExpect(jsonPath("$.eligibleCount").value(2))
                .andExpect(jsonPath("$.items.length()").value(2));
        mvc.perform(get(API).param("hours", "169")).andExpect(status().isBadRequest());
        mvc.perform(get("/settings/notifications/deadlines").param("hours", "0")).andExpect(status().isBadRequest());
        when(discord.destinationKey()).thenReturn(Optional.empty());
        mvc.perform(get("/settings/notifications/deadlines")).andExpect(status().isOk())
                .andExpect(content().string(containsString("마감 자동 발송 꺼짐")))
                .andExpect(content().string(containsString("발송 대상 2건")))
                .andExpect(content().string(containsString("2027.01.07 05:00 KST 종료")));
        sender.dispatchNext();
        assertThat(statuses()).isEmpty();
        verify(discord, never()).send(any(), any(), any());
    }

    @Test
    void excludesUpcomingUnknownStartCancelledMutedAndUnfollowed() {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-29T11:00:00Z"));
        assertThat(deadlines.preview(168).items()).extracting(DeadlineService.Item::reason)
                .containsExactlyInAnyOrder("시작 전", "시작 시각 미확정");
        when(clock.instant()).thenReturn(NOW);
        editor.changeCancellation(game, "pale-end-registration", 0, true);
        preferences.save(game, Set.of(NewsCategory.NEWS));
        assertThat(deadlines.preview(null).items()).extracting(DeadlineService.Item::reason)
                .containsExactly("이벤트 알림 꺼짐");
        sender.dispatchNext();
        preferences.save(game, Set.of());
        sender.dispatchNext();
        preferences.reset(game);
        favorites.setFavorite(game, false);
        assertThat(deadlines.preview(null).items()).isEmpty();
        sender.dispatchNext();
        assertThat(statuses()).isEmpty();
    }

    @Test
    void sendsOncePerDeadlineAndDestinationAndShowsOriginalDeadlineInHistory() throws Exception {
        editor.changeCancellation(game, "pale-end-registration", 0, true);
        when(clock.instant()).thenReturn(NOW.minusSeconds(1));
        sender.dispatchNext();
        assertThat(statuses()).isEmpty();
        when(clock.instant()).thenReturn(NOW);
        String message = deadlines.preview(null).items().getFirst().message();
        sender.dispatchNext();
        db.update("UPDATE game_events SET title='수정됨', revision=revision+1 WHERE game_id=? AND event_key='supply-2'", game);
        sender.dispatchNext();
        verify(discord).send(anyString(), eq(message), anyString());
        assertThat(deadlines.preview(null).eligibleCount()).isZero();
        db.update("UPDATE game_events SET ends_at='2027-01-06 19:00:00' WHERE game_id=? AND event_key='supply-2'", game);
        sender.dispatchNext();
        when(discord.destinationKey()).thenReturn(Optional.of("another-destination"));
        sender.dispatchNext();
        assertThat(statuses()).containsExactly("SENT", "SENT", "SENT");
        mvc.perform(get("/settings/notifications/history").param("gameId", Long.toString(game)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("이벤트 마감 2027.01.07 05:00")))
                .andExpect(content().string(containsString("이벤트 마감 2027.01.07 04:00")));
    }

    @Test
    void queueIncludesDeadlineRetriesWithTheOriginalEndTime() throws Exception {
        when(discord.send(any(), any(), any())).thenReturn(new Result(RETRY, "TEMPORARY", 0));
        sender.dispatchNext();
        mvc.perform(get("/api/notifications/queue")).andExpect(status().isOk())
                .andExpect(jsonPath("$.remindersEnabled").value(true))
                .andExpect(jsonPath("$.items[0].deadlineAt").value(END.toString()))
                .andExpect(jsonPath("$.groups[0].retry").value(1));
        mvc.perform(get("/settings/notifications/queue")).andExpect(status().isOk())
                .andExpect(content().string(containsString("마감 2027.01.07 05:00")));
        verify(discord, times(1)).send(any(), any(), any());
    }

    @Test
    void retryRespectsDestinationLimitAndSkipsUnknown() {
        when(discord.send(any(), any(), any())).thenReturn(new Result(RETRY, "LIMIT", 45),
                new Result(UNKNOWN, "TIMEOUT", 0), new Result(SENT, null, 0));
        sender.dispatchNext();
        when(clock.instant()).thenReturn(NOW.plusSeconds(44));
        sender.dispatchNext();
        assertThat(deadlines.preview(null).eligibleCount()).isZero();
        assertThat(statuses()).containsExactly("FAILED");
        when(clock.instant()).thenReturn(NOW.plusSeconds(45));
        sender.dispatchNext();
        sender.dispatchNext();
        sender.dispatchNext();
        assertThat(statuses()).containsExactly("UNKNOWN", "SENT");
        verify(discord, times(3)).send(any(), any(), any());
    }

    @Test
    void rescheduleAndCancellationInvalidateRetries() {
        when(discord.send(any(), any(), any())).thenReturn(new Result(RETRY, "TEMPORARY", 0));
        sender.dispatchNext();
        sender.dispatchNext();
        editor.changeCancellation(game, "pale-end-registration", 0, true);
        db.update("UPDATE game_events SET ends_at='2027-01-07 19:00:00' WHERE game_id=? AND event_key='supply-2'", game);
        when(clock.instant()).thenReturn(NOW.plusSeconds(30));
        sender.dispatchNext();
        assertThat(statuses()).containsExactly("CANCELLED", "CANCELLED");
        verify(discord, times(2)).send(any(), any(), any());
    }

    @Test
    void noRetryAfterMuteOrAtExactEnd() {
        when(discord.send(any(), any(), any())).thenReturn(new Result(RETRY, "TEMPORARY", 0));
        sender.dispatchNext();
        preferences.save(game, Set.of());
        sender.dispatchNext();
        assertThat(statuses()).containsExactly("CANCELLED");
        preferences.reset(game);
        sender.dispatchNext();
        when(clock.instant()).thenReturn(END);
        sender.dispatchNext();
        assertThat(deadlines.preview(null).items()).isEmpty();
        assertThat(statuses()).containsExactly("CANCELLED", "CANCELLED");
    }

    private java.util.List<String> statuses() {
        return db.queryForList("SELECT status FROM notification_deliveries WHERE event_game_id=? ORDER BY id",
                String.class, game);
    }
}
