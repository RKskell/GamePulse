package dev.gamepulse;

import dev.gamepulse.external.AppStoreClient;
import dev.gamepulse.dto.Announcement;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.service.DeliveryService;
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

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:endfield;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class EndfieldIntegrationTest {
    private static final long APP_ID = 6752642477L;
    private static final String NAME = "명일방주: 엔드필드";
    private static final String LINK = "https://apps.apple.com/kr/app/id" + APP_ID;
    private static final String SAMPLE = """
            {"resultCount":1,"results":[{"trackId":6752642477,"version":"1.7.2",
              "currentVersionReleaseDate":"2026-11-24T22:15:50Z"}]}
            """;

    @Autowired AppStoreClient apple;
    @Autowired JdbcTemplate db;
    @Autowired FeedService feed;
    @Autowired FavoriteService favorites;
    @Autowired NewsBatchService batches;
    @Autowired DeliveryService sender;
    @Autowired MockMvc mvc;
    @MockitoBean DiscordWebhookClient discord;

    @Test
    void collectRelease() throws Exception {
        boolean live = Boolean.getBoolean("endfield.live");
        var release = live ? apple.fetch(APP_ID) : apple.parse(APP_ID, SAMPLE);

        var game = feed.games("엔드필드").getFirst();
        assertThat(game.steamAppId()).isNull();
        assertThat(game.appStoreId()).isEqualTo(APP_ID);
        favorites.setFavorite(game.id(), true);
        when(discord.destinationKey()).thenReturn(Optional.of("mock"));
        when(discord.send(any(), any(), any())).thenReturn(
                new DiscordWebhookClient.Result(DiscordWebhookClient.Outcome.SENT, null, 0));

        // Simulate an existing subscription whose previous version was already collected.
        var baseline = new Announcement("baseline", "이전 버전", LINK, release.publishedAt().minusSeconds(60));
        assertThat(batches.storeAppStoreRelease(game.id(), baseline)).isOne();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class)).isZero();
        assertThat(batches.storeAppStoreRelease(game.id(), release)).isOne();
        assertThat(batches.storeAppStoreRelease(game.id(), release)).isZero();
        var stale = new Announcement("older", "지연된 응답", LINK, baseline.publishedAt());
        assertThat(batches.storeAppStoreRelease(game.id(), stale)).isZero();
        mvc.perform(get("/api/news").param("favoritesOnly", "true").param("q", "iOS"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].source").value("APP_STORE_KR"))
                .andExpect(jsonPath("$[0].gameName").value(NAME))
                .andExpect(jsonPath("$[0].title").value(release.title()))
                .andExpect(jsonPath("$[0].sourceUrl").value(LINK));
        sender.dispatchNext();
        sender.dispatchNext();
        verify(discord, times(1)).send(NAME, release.title(), LINK);
        assertThat(db.queryForObject("SELECT status FROM notification_deliveries", String.class)).isEqualTo("SENT");
        if (live) {
            System.out.printf("Endfield KR %s %s | H2 verified, mock Discord x1%n",
                    release.externalId(), release.publishedAt());
        }
    }

    @Test
    void rejectsEmptyOrWrongAppResponses() {
        assertThatThrownBy(() -> apple.parse(APP_ID, "{\"results\":[]}")).isInstanceOf(org.springframework.web.client.RestClientException.class);
        assertThatThrownBy(() -> apple.parse(APP_ID, SAMPLE.replace("6752642477", "123")))
                .isInstanceOf(org.springframework.web.client.RestClientException.class);
    }
}
