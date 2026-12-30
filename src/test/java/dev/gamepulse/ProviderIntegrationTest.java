package dev.gamepulse;

import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.dto.Announcement;
import dev.gamepulse.dto.Trailer;
import dev.gamepulse.dto.YouTubeChannel;
import dev.gamepulse.external.AppStoreClient;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.external.YouTubeClient;
import dev.gamepulse.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:providers;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false", "gamepulse.discord.categories=UPDATE"
})
@Transactional
class ProviderIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");
    @Autowired NewsCollectionService collector;
    @Autowired NewsBatchService batches;
    @Autowired FeedService feed;
    @Autowired FavoriteService favorites;
    @Autowired TrailerService trailers;
    @Autowired JdbcTemplate db;
    @MockitoBean AppStoreClient apple;
    @MockitoBean YouTubeClient youtube;
    @MockitoBean DiscordWebhookClient discord;
    @MockitoBean Clock clock;

    private Announcement item(String id, String title, int seconds) {
        return new Announcement(id, title, "https://example.org/" + id, NOW.plusSeconds(seconds));
    }

    @Test
    void appleOutageIsIsolatedAndOnlyNewReleasesAreEnqueued() {
        when(clock.instant()).thenReturn(NOW);
        when(discord.destinationKey()).thenReturn(Optional.of("mock"));
        var game = feed.games("엔드필드").getFirst();
        favorites.setFavorite(game.id(), true);
        when(apple.fetch(anyLong())).thenReturn(item("1", "첫 버전", 0));
        when(apple.fetch(1599719154L)).thenThrow(new RestClientException("offline"));
        when(apple.fetch(game.appStoreId())).thenReturn(item("1", "첫 버전", 0), item("2", "새 버전", 1));
        collector.collectAppStore();
        collector.collectAppStore();
        collector.collectAppStore();
        verify(apple, times(12)).fetch(anyLong());
        var items = feed.search(null, "", false, 0, 20).getContent();
        assertThat(items).hasSize(4).allMatch(n -> n.category() == NewsCategory.UPDATE);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class)).isOne();
    }

    @Test
    void categoryFilterAffectsQueueOnly() {
        when(clock.instant()).thenReturn(NOW);
        when(discord.destinationKey()).thenReturn(Optional.of("mock"));
        long id = feed.games("Counter").getFirst().id();
        favorites.setFavorite(id, true);
        batches.storeSteam(id, List.of());
        batches.storeSteam(id, List.of(item("1", "Maintenance update", 1), item("2", "이벤트", 2),
                item("3", "Patch notes", 3), item("4", "소식", 4)));
        assertThat(feed.search(id, "", true, 0, 10).getContent()).hasSize(4);
        assertThat(db.queryForList("""
                SELECT n.title FROM notification_deliveries d JOIN news_items n ON d.news_item_id=n.id
                """, String.class)).containsExactly("Patch notes");
    }

    @Test
    void channelSearchSurvivesMissingVideosAndAnotherChannelsFailure() {
        when(clock.instant()).thenReturn(NOW);
        when(youtube.configured()).thenReturn(true);
        var game = feed.games("명조").getFirst();
        db.update("DELETE FROM trailers WHERE game_id=?", game.id());
        assertThat(trailers.channelIds()).hasSize(4)
                .containsEntry(game.id(), "UCKuq0c-RXYaulECSuu5hFug")
                .containsEntry(feed.games("엔드필드").getFirst().id(), "UCIf9gYpmmIJV7flBhUhuqYQ")
                .containsEntry(feed.games("스타레일").getFirst().id(), "UCH33CJMcI0XZUpIhWRHiUuw")
                .containsEntry(feed.games("원신").getFirst().id(), "UCcum1rCJ5GJeQ_xv0xrohqg");
        var clip = new Trailer(game.id(), game.name(), "1234567890B", "신규 PV", "공식 영상", NOW);
        when(youtube.recent(any())).thenAnswer(call -> {
            YouTubeChannel channel = call.getArgument(0);
            if (channel.gameId() != game.id()) throw new RestClientException("unavailable");
            return List.of(clip);
        });
        trailers.refresh();
        verify(youtube, times(4)).recent(any());
        assertThat(trailers.search(game.id(), "", false)).containsExactly(clip);
        when(clock.instant()).thenReturn(NOW.plusSeconds(86400));
        assertThat(trailers.search(game.id(), "", false)).isEmpty();
    }

    @Test
    void videoRefreshDeduplicatesAndRetainsCuratedCatalogDuringOutage() {
        when(clock.instant()).thenReturn(NOW);
        when(youtube.configured()).thenReturn(true);
        var game = feed.games("엔드필드").getFirst();
        var clip = new Trailer(game.id(), game.name(), "1234567890A", "새 PV", "공식 영상", NOW);
        when(youtube.recent(any())).thenAnswer(call -> {
            YouTubeChannel channel = call.getArgument(0);
            var duplicate = new Trailer(game.id(), game.name(), "qZijew4BVvs", "출시 PV", "공식 영상", NOW);
            return channel.gameId() == game.id() ? List.of(clip, duplicate) : List.of();
        });
        trailers.refresh();
        verify(youtube, times(4)).recent(any());
        doThrow(new RestClientException("quota")).when(youtube).recent(any());
        trailers.refresh();
        assertThat(trailers.search(null, "", false)).hasSize(15).startsWith(clip);
        when(clock.instant()).thenReturn(NOW.plusSeconds(86400));
        assertThat(trailers.search(null, "", false)).hasSize(14);
    }
}
