package dev.gamepulse;

import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.external.DiscordWebhookClient.Result;
import dev.gamepulse.external.SteamNewsClient;
import dev.gamepulse.external.SteamNewsClient.Announcement;
import dev.gamepulse.repository.DeliveryRepository;
import dev.gamepulse.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static dev.gamepulse.external.DiscordWebhookClient.Outcome.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${GAMEPULSE_TEST_DB_URL:jdbc:h2:mem:notifications;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1}",
        "spring.datasource.username=${GAMEPULSE_TEST_DB_USERNAME:sa}",
        "spring.datasource.password=${GAMEPULSE_TEST_DB_PASSWORD:}",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false"
})
@Transactional
class NotificationIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-27T00:00:00.123456900Z");
    private static final Announcement OLD = item("1");
    private static final Announcement NEW = item("2");
    private static final Result OK = new Result(SENT, null, 0);

    @Autowired NewsCollectionService collection;
    @Autowired SteamBatchService batches;
    @Autowired DeliveryService sender;
    @Autowired DeliveryRepository deliveries;
    @Autowired FavoriteService favorites;
    @Autowired FeedService feed;
    @Autowired JdbcTemplate db;
    @MockitoBean SteamNewsClient steam;
    @MockitoBean DiscordWebhookClient discord;
    @MockitoBean Clock clock;
    private long gameId;

    private static Announcement item(String id) {
        return new Announcement(id, "Update " + id, "https://example.org/" + id, NOW);
    }

    @BeforeEach
    void setup() {
        when(clock.instant()).thenReturn(NOW);
        when(discord.destinationKey()).thenReturn(Optional.of("discord-test"));
        when(discord.send(anyString(), anyString(), anyString())).thenReturn(OK);
        gameId = feed.games("Counter").getFirst().id();
        favorites.setFavorite(gameId, true);
    }

    private void queueOne() {
        batches.store(gameId, List.of(OLD));
        batches.store(gameId, List.of(OLD, NEW));
    }

    private int count() {
        return db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class);
    }

    private String state() {
        return db.queryForObject("SELECT status FROM notification_deliveries", String.class);
    }

    @Test
    void initialLoadAfterOutageSkipsBacklogThenSendsOnlyNewFavoriteOnce() {
        when(steam.fetch(730)).thenThrow(new ResourceAccessException("offline"))
                .thenReturn(List.of(OLD)).thenReturn(List.of(NEW, NEW, OLD));
        when(steam.fetch(570)).thenReturn(List.of(OLD)).thenReturn(List.of(OLD, NEW));
        collection.collect();
        collection.collect();
        assertThat(count()).isZero();
        collection.collect();
        collection.collect();
        assertThat(count()).isOne();
        assertThat(state()).isEqualTo("PENDING");
        sender.dispatchNext();
        sender.dispatchNext();
        collection.collect();
        assertThat(state()).isEqualTo("SENT");
        assertThat(db.queryForObject("SELECT COUNT(sent_at) FROM notification_deliveries", Integer.class)).isOne();
        verify(discord, times(1)).send("Counter-Strike 2", NEW.title(), NEW.url());
    }

    @Test
    void emptyInitialFeedIsSuccessfulAndNonFavoritesAreNotBackfilled() {
        batches.store(gameId, List.of());
        favorites.setFavorite(gameId, false);
        batches.store(gameId, List.of(OLD));
        favorites.setFavorite(gameId, true);
        batches.store(gameId, List.of(OLD, NEW));
        assertThat(count()).isOne();
        sender.dispatchNext();
        verify(discord).send("Counter-Strike 2", NEW.title(), NEW.url());
    }

    @Test
    void disabledCollectionDoesNotGenerateALaterBacklog() {
        when(discord.destinationKey()).thenReturn(Optional.empty());
        queueOne();
        assertThat(count()).isZero();
        when(discord.destinationKey()).thenReturn(Optional.of("discord-test"));
        batches.store(gameId, List.of(NEW, OLD));
        assertThat(count()).isZero();
    }

    @Test
    void changingWebhookDoesNotRoutePendingMessagesToTheNewDestination() {
        queueOne();
        when(discord.destinationKey()).thenReturn(Optional.of("other"));
        sender.dispatchNext();
        assertThat(state()).isEqualTo("PENDING");
        verify(discord, never()).send(any(), any(), any());
    }

    @Test
    void unfollowCancelsPendingEvenIfRefollowed() {
        queueOne();
        favorites.setFavorite(gameId, false);
        favorites.setFavorite(gameId, true);
        sender.dispatchNext();
        assertThat(state()).isEqualTo("CANCELLED");
        verify(discord, never()).send(any(), any(), any());
    }

    @Test
    void temporaryFailuresBackOffAndStopAfterThreeAttempts() {
        queueOne();
        when(discord.send(any(), any(), any())).thenReturn(new Result(RETRY, "HTTP_503", 0));
        for (long seconds : new long[]{0, 29, 30, 149, 150, 3600}) {
            when(clock.instant()).thenReturn(NOW.plusSeconds(seconds));
            sender.dispatchNext();
        }
        verify(discord, times(3)).send(any(), any(), any());
        assertThat(state()).isEqualTo("FAILED");
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM notification_deliveries
                WHERE last_error = 'HTTP_503' AND attempt_count = 3 AND next_attempt_at IS NULL
                """, Integer.class)).isOne();
    }

    @Test
    void rateLimitPausesTheDestinationAndRetryCanSucceed() {
        queueOne();
        batches.store(gameId, List.of(item("3")));
        when(discord.send(any(), any(), any())).thenReturn(new Result(RETRY, "HTTP_429", 90)).thenReturn(OK);
        sender.dispatchNext();
        when(clock.instant()).thenReturn(NOW.plusSeconds(89));
        sender.dispatchNext();
        verify(discord, times(1)).send(any(), any(), any());
        when(clock.instant()).thenReturn(NOW.plusSeconds(91));
        sender.dispatchNext();
        sender.dispatchNext();
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM notification_deliveries WHERE status = 'SENT' AND last_error IS NULL
                """, Integer.class)).isEqualTo(2);
    }

    @Test
    void permanentFailureIsNotRetried() {
        queueOne();
        when(discord.send(any(), any(), any())).thenReturn(new Result(FAILED, "HTTP_404", 0));
        sender.dispatchNext();
        when(clock.instant()).thenReturn(NOW.plusSeconds(3600));
        sender.dispatchNext();
        verify(discord, times(1)).send(any(), any(), any());
        assertThat(state()).isEqualTo("FAILED");
    }

    @Test
    void interruptedWorkerDoesNotResendAnUnconfirmedPost() {
        queueOne();
        assertThat(deliveries.claim("discord-test", NOW, 3)).isPresent();
        assertThat(deliveries.claim("discord-test", NOW, 3)).isEmpty();
        when(clock.instant()).thenReturn(NOW.plusSeconds(121));
        sender.dispatchNext();
        assertThat(state()).isEqualTo("UNKNOWN");
        verify(discord, never()).send(any(), any(), any());
    }

    @Test
    void unexpectedExceptionIsRedactedAndDoesNotBlockFeedReads() {
        queueOne();
        when(discord.send(any(), any(), any())).thenThrow(new IllegalStateException("sensitive content"));
        sender.dispatchNext();
        assertThat(state()).isEqualTo("UNKNOWN");
        assertThat(db.queryForObject("SELECT last_error FROM notification_deliveries", String.class))
                .isEqualTo("CLIENT_ERROR");
        assertThat(feed.search(gameId, "", true, 0, 10).getContent()).hasSize(2);
    }
}
