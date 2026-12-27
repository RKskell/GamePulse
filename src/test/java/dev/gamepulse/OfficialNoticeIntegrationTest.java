package dev.gamepulse;

import dev.gamepulse.dto.Announcement;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.external.EndfieldFeed;
import dev.gamepulse.service.DeliveryService;
import dev.gamepulse.service.FavoriteService;
import dev.gamepulse.service.FeedService;
import dev.gamepulse.service.NewsBatchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${GAMEPULSE_TEST_DB_URL:jdbc:h2:mem:official;MODE=MySQL;DATABASE_TO_LOWER=TRUE}",
        "spring.datasource.username=${GAMEPULSE_TEST_DB_USERNAME:sa}",
        "spring.datasource.password=${GAMEPULSE_TEST_DB_PASSWORD:}",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false",
        "gamepulse.discord.categories=MAINTENANCE,CHARACTER,EVENT"
})
@AutoConfigureMockMvc
@Transactional
class OfficialNoticeIntegrationTest {
    @Autowired NewsBatchService batches;
    @Autowired FeedService feed;
    @Autowired FavoriteService favorites;
    @Autowired EndfieldFeed parser;
    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    @MockitoBean DiscordWebhookClient discord;
    @Autowired DeliveryService sender;
    private long id;

    @BeforeEach
    void setUp() {
        id = feed.games("엔드필드").getFirst().id();
        favorites.setFavorite(id, true);
        when(discord.destinationKey()).thenReturn(Optional.of("mock-notices"));
        when(discord.send(any(), any(), any())).thenReturn(
                new DiscordWebhookClient.Result(DiscordWebhookClient.Outcome.SENT, null, 0));
    }

    private Announcement notice(String number, String title) throws Exception {
        String xml = """
                <feed xmlns="http://www.w3.org/2005/Atom"><entry><title>%s</title>
                <link href="https://endfield.gryphline.com/ko-kr/news/%s"/>
                <updated>2026-12-22T00:00:00Z</updated></entry></feed>
                """.formatted(title, number);
        return parser.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).getFirst();
    }

    private int count() {
        return db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class);
    }

    @Test
    void firstSyncIsPerInputAndNewMultiTopicPostOnlySendsOnce() throws Exception {
        var previous = notice("0020", "이벤트");
        var imported = notice("0021", "정기 점검");
        var fresh = notice("0022", "신규 캐릭터 공개 이벤트");
        batches.storeAppStoreRelease(id, new Announcement("v1", "iOS 버전", "https://example.org", previous.publishedAt()));
        assertThat(batches.storeEndfield("LOCAL", List.of(previous))).isOne();
        assertThat(batches.storeEndfield("ALERTS", List.of(previous, imported))).isOne();
        assertThat(count()).isZero();
        assertThat(batches.storeEndfield("ALERTS", List.of(fresh, fresh, imported))).isOne();
        assertThat(batches.storeEndfield("LOCAL", List.of(fresh))).isZero();
        assertThat(count()).isOne();
        sender.dispatchNext();
        sender.dispatchNext();
        verify(discord, times(1)).send("명일방주: 엔드필드", "[신규 캐릭터 · 이벤트] 신규 캐릭터 공개 이벤트",
                EndfieldFeed.HOME + "/0022");
        mvc.perform(get("/api/news?favoritesOnly=true&officialTopic=CHARACTER"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].source").value("ENDFIELD_KR"))
                .andExpect(jsonPath("$[0].externalId").value("0022"))
                .andExpect(jsonPath("$[0].categories[1]").value("EVENT"))
                .andExpect(jsonPath("$[0].officialTopics").doesNotExist());
        mvc.perform(get("/api/games/{id}/news?officialTopic=MAINTENANCE", id))
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/games/{id}?officialTopic=CHARACTER", id)).andExpect(status().isOk())
                .andExpect(content().string(containsString("엔드필드 공식 홈페이지")))
                .andExpect(content().string(containsString("/ko-kr/news/0022")));
        mvc.perform(get("/api/news?officialTopic=invalid")).andExpect(status().isBadRequest());
    }

    @Test
    void validEmptyBaselineAllowsNextEventAndHonorsUnsubscribe() throws Exception {
        batches.storeEndfield("ALERTS", List.of());
        batches.storeEndfield("ALERTS", List.of(notice("91", "버전 업데이트"), notice("92", "새로운 오퍼레이터")));
        assertThat(count()).isOne();
        favorites.setFavorite(id, false);
        batches.storeEndfield("ALERTS", List.of(notice("93", "점검")));
        assertThat(count()).isOne();
        assertThat(db.queryForObject("SELECT status FROM notification_deliveries", String.class)).isEqualTo("CANCELLED");
        sender.dispatchNext();
        verify(discord, never()).send(any(), any(), any());
    }
}
