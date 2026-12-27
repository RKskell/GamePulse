package dev.gamepulse;

import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.dto.Announcement;
import dev.gamepulse.repository.DeliveryRepository;
import dev.gamepulse.repository.NewsRepository;
import dev.gamepulse.service.DeliveryService;
import dev.gamepulse.service.FavoriteService;
import dev.gamepulse.service.FeedService;
import dev.gamepulse.service.NewsBatchService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationRestartTest {
    // A DATETIME(6) column may round this instant up to the next microsecond.
    private static final Instant NOW = Instant.parse("2026-12-27T00:00:00.123456900Z");
    private final String url = "jdbc:h2:mem:" + UUID.randomUUID()
            + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeTransport {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        @Primary
        DiscordWebhookClient testDiscord() {
            var client = mock(DiscordWebhookClient.class);
            when(client.destinationKey()).thenReturn(Optional.of("test"));
            when(client.send(any(), any(), any())).thenAnswer(call -> {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                return new DiscordWebhookClient.Result(DiscordWebhookClient.Outcome.SENT, null, 0);
            });
            return client;
        }
    }

    private ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(GamePulseApplication.class, FakeTransport.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=" + url, "--spring.datasource.username=sa",
                        "--spring.datasource.password=", "--gamepulse.steam.enabled=false",
                        "--gamepulse.discord.enabled=false", "--gamepulse.discord.webhook-url=");
    }

    private Announcement item(String id) {
        return new Announcement(id, "News " + id, "https://example.org/" + id, NOW);
    }

    @Test
    void restartKeepsConfirmedAndInFlightRowsAndResumesOnlyPendingWork() {
        long id;
        try (var first = start()) {
            id = first.getBean(FeedService.class).games("Dota").getFirst().id();
            first.getBean(FavoriteService.class).setFavorite(id, true);
            var batches = first.getBean(NewsBatchService.class);
            batches.storeSteam(id, List.of(item("1")));
            batches.storeSteam(id, List.of(item("2")));
            first.getBean(DeliveryService.class).dispatchNext();
            verify(first.getBean(DiscordWebhookClient.class)).send("Dota 2", "News 2", "https://example.org/2");
            batches.storeSteam(id, List.of(item("3"), item("4")));
            assertThat(first.getBean(DeliveryRepository.class).claim("test", NOW, 3)).isPresent();
        }
        try (var next = start()) {
            var sender = next.getBean(DeliveryService.class);
            next.getBean(NewsBatchService.class).storeSteam(id, List.of(item("1"), item("2"), item("3"), item("4")));
            sender.dispatchNext();
            sender.dispatchNext();
            var client = next.getBean(DiscordWebhookClient.class);
            verify(client, times(1)).send(any(), any(), any());
            verify(client).send("Dota 2", "News 4", "https://example.org/4");
            assertThat(next.getBean(JdbcTemplate.class).queryForList(
                    "SELECT status FROM notification_deliveries ORDER BY id", String.class))
                    .containsExactly("SENT", "SENDING", "SENT");
        }
    }

    @Test
    void queueFailureRollsBackNewsAndConcurrentCollectorsOnlyEnqueueOnce() throws Exception {
        try (var app = start()) {
            long id = app.getBean(FeedService.class).games("Dota").getFirst().id();
            app.getBean(FavoriteService.class).setFavorite(id, true);
            var batches = app.getBean(NewsBatchService.class);
            batches.storeSteam(id, List.of(item("1")));
            var client = app.getBean(DiscordWebhookClient.class);
            when(client.destinationKey()).thenReturn(Optional.of("a".repeat(65)));
            assertThatThrownBy(() -> batches.storeSteam(id, List.of(item("2"))))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThat(app.getBean(NewsRepository.class).count()).isOne();

            when(client.destinationKey()).thenReturn(Optional.of("test"));
            try (var pool = Executors.newFixedThreadPool(2)) {
                var first = pool.submit(() -> batches.storeSteam(id, List.of(item("2"))));
                var second = pool.submit(() -> batches.storeSteam(id, List.of(item("2"))));
                assertThat(first.get() + second.get()).isOne();
            }
            assertThat(app.getBean(NewsRepository.class).count()).isEqualTo(2);
            assertThat(app.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT COUNT(*) FROM notification_deliveries", Integer.class)).isOne();
        }
    }
}
