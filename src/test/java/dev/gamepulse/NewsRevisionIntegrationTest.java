package dev.gamepulse;

import dev.gamepulse.dto.Announcement;
import dev.gamepulse.dto.NewsView;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.external.EndfieldFeed;
import dev.gamepulse.service.DeliveryService;
import dev.gamepulse.service.FavoriteService;
import dev.gamepulse.service.FeedService;
import dev.gamepulse.service.NewsBatchService;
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

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static dev.gamepulse.domain.NewsCategory.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${GAMEPULSE_TEST_DB_URL:jdbc:h2:mem:revisions;MODE=MySQL;DATABASE_TO_LOWER=TRUE}",
        "spring.datasource.username=${GAMEPULSE_TEST_DB_USERNAME:sa}",
        "spring.datasource.password=${GAMEPULSE_TEST_DB_PASSWORD:}",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class NewsRevisionIntegrationTest {
    private static final Instant FIRST = Instant.parse("2026-12-29T00:00:00Z");
    private static final Instant CHANGE = FIRST.plusSeconds(3600);
    private static final Announcement ORIGINAL = new Announcement("100", "점검 <10시>", "https://example.org/old",
            FIRST.minusSeconds(600));
    private static final Announcement EDIT = new Announcement("100", "이벤트 12시", "https://example.org/new", CHANGE);

    @Autowired NewsBatchService batches;
    @Autowired FavoriteService favorites;
    @Autowired FeedService feed;
    @Autowired DeliveryService sender;
    @Autowired EntityManager entities;
    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    @MockitoBean Clock clock;
    @MockitoBean DiscordWebhookClient discord;
    private long gameId;

    @BeforeEach
    void setup() {
        when(clock.instant()).thenReturn(FIRST);
        when(discord.destinationKey()).thenReturn(Optional.of("mock"));
        when(discord.send(any(), any(), any())).thenReturn(
                new DiscordWebhookClient.Result(DiscordWebhookClient.Outcome.SENT, null, 0));
        gameId = feed.games("Counter").getFirst().id();
        favorites.setFavorite(gameId, true);
    }

    private NewsView read(long id) {
        entities.flush();
        entities.clear();
        var items = feed.search(id, "", false, 0, 20).getContent();
        assertThat(items).hasSize(1);
        return items.getFirst();
    }

    private int deliveries() {
        return db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class);
    }

    @Test
    void manualObservationSurvivesMissingEntryWithoutChangingDeliveryOrRevision() throws Exception {
        long game = feed.games("엔드필드").getFirst().id();
        favorites.setFavorite(game, true);
        batches.storeEndfield("LOCAL", List.of());
        var item = new Announcement("0740", "이벤트", EndfieldFeed.HOME + "/0740", FIRST, List.of(EVENT));
        batches.storeEndfield("LOCAL", List.of(item));
        var news = read(game);
        assertThat(deliveries()).isOne();
        String path = "/api/news/" + news.id() + "/source-check?revision=0";
        when(clock.instant()).thenReturn(CHANGE);
        mvc.perform(post(path).param("check", "UNREACHABLE").header("Origin", "http://localhost"))
                .andExpect(status().isNoContent());
        batches.storeEndfield("LOCAL", List.of());
        mvc.perform(get("/api/games/{id}/news", game))
                .andExpect(jsonPath("$[0].sourceCheck").value("UNREACHABLE"))
                .andExpect(jsonPath("$[0].sourceCheckedAt").value(CHANGE.toString()))
                .andExpect(jsonPath("$[0].revisionCount").value(0));
        mvc.perform(get("/favorites")).andExpect(content().string(containsString("연결 실패")))
                .andExpect(content().string(containsString("2026.12.29 10:00")))
                .andExpect(content().string(containsString(item.url())));
        mvc.perform(post(path).param("check", "REMOVAL_NOTICE")).andExpect(status().isNoContent());
        batches.storeEndfield("LOCAL", List.of(item));
        mvc.perform(get("/api/news")).andExpect(jsonPath("$[0].sourceCheck").value("REMOVAL_NOTICE"));
        mvc.perform(post(path).param("check", "VISIBLE")).andExpect(status().isNoContent());
        mvc.perform(get("/games/{id}", game)).andExpect(content().string(containsString("원문 열림")));
        mvc.perform(delete(path)).andExpect(status().isNoContent());
        assertThat(read(game)).isEqualTo(news);
        assertThat(deliveries()).isOne();
        verify(discord, never()).send(any(), any(), any());
    }

    @Test
    void linkChangeInvalidatesObservationAndRejectsOldForm() throws Exception {
        batches.storeSteam(gameId, List.of(ORIGINAL));
        long id = read(gameId).id();
        String path = "/api/news/" + id + "/source-check";
        mvc.perform(post(path).param("revision", "0").param("check", "NOT_FOUND"))
                .andExpect(status().isNoContent());
        batches.storeSteam(gameId, List.of(new Announcement("100", "새 제목", ORIGINAL.url(), FIRST)));
        assertThat(read(gameId).sourceCheck().name()).isEqualTo("NOT_FOUND");
        batches.storeSteam(gameId, List.of(EDIT));
        var changed = read(gameId);
        assertThat(changed.sourceCheck()).isNull();
        assertThat(changed.sourceCheckedAt()).isNull();
        mvc.perform(post(path).param("revision", "0").param("check", "VISIBLE"))
                .andExpect(status().isConflict());
        mvc.perform(post(path).param("revision", "2").param("check", "RESTRICTED"))
                .andExpect(status().isNoContent());
        mvc.perform(delete(path).param("revision", "1")).andExpect(status().isConflict());
        mvc.perform(delete(path).param("revision", "2").header("Origin", "https://example.org"))
                .andExpect(status().isForbidden());
        assertThat(read(gameId).sourceCheck().name()).isEqualTo("RESTRICTED");
    }

    @Test
    void invalidRequestsAndAppStoreRowsCannotBeMarked() throws Exception {
        long game = feed.games("원신").getFirst().id();
        batches.storeAppStoreRelease(game, ORIGINAL);
        String path = "/api/news/" + read(game).id() + "/source-check?revision=0";
        mvc.perform(post(path).param("check", "DELETED")).andExpect(status().isBadRequest());
        mvc.perform(post(path).param("check", "VISIBLE").header("Origin", "https://example.org"))
                .andExpect(status().isForbidden());
        mvc.perform(post(path).param("check", "VISIBLE")).andExpect(status().isConflict());
        mvc.perform(get("/")).andExpect(content().string(not(containsString("원문 상태 기록"))));
        assertThat(read(game).sourceCheck()).isNull();
    }

    @Test
    void steamEditPreservesIdentityAndTimesWhileSearchAndHtmlReflectTheNewTitle() throws Exception {
        assertThat(batches.storeSteam(gameId, List.of(ORIGINAL))).isOne();
        var first = read(gameId);
        assertThat(first.revisedAt()).isNull();
        assertThat(first.revisionCount()).isZero();
        when(clock.instant()).thenReturn(CHANGE);
        assertThat(batches.storeSteam(gameId, List.of(EDIT, ORIGINAL))).isZero();
        var revised = read(gameId);
        assertThat(revised.id()).isEqualTo(first.id());
        assertThat(revised.collectedAt()).isEqualTo(FIRST);
        assertThat(revised.publishedAt()).isEqualTo(ORIGINAL.publishedAt());
        assertThat(revised.sourceUrl()).isEqualTo(EDIT.url());
        assertThat(revised.category()).isEqualTo(EVENT);
        assertThat(revised.revisedAt()).isEqualTo(CHANGE);
        assertThat(revised.revisionCount()).isOne();
        assertThat(revised.previousTitle()).isEqualTo(ORIGINAL.title());
        when(clock.instant()).thenReturn(CHANGE.plusSeconds(3600));
        assertThat(batches.storeSteam(gameId, List.of(EDIT))).isZero();
        assertThat(read(gameId)).isEqualTo(revised);
        assertThat(deliveries()).isZero();

        mvc.perform(get("/api/news").param("q", "점검")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/news").param("q", "이벤트")).andExpect(jsonPath("$[0].revisionCount").value(1))
                .andExpect(jsonPath("$[0].revisedAt").value(CHANGE.toString()))
                .andExpect(jsonPath("$[0].previousTitle").value(ORIGINAL.title()))
                .andExpect(jsonPath("$[0].alertsManaged").doesNotExist());
        mvc.perform(get("/games/{id}", gameId)).andExpect(status().isOk())
                .andExpect(content().string(containsString("수정 감지 1회 · 2026.12.29 10:00")))
                .andExpect(content().string(containsString("점검 &lt;10시&gt;")))
                .andExpect(content().string(not(containsString("점검 <10시>"))));
    }

    @Test
    void pendingDeliveryReadsLatestContentAndSentDeliveryIsNeverRequeued() {
        batches.storeSteam(gameId, List.of());
        batches.storeSteam(gameId, List.of(ORIGINAL));
        when(clock.instant()).thenReturn(CHANGE);
        batches.storeSteam(gameId, List.of(EDIT));
        read(gameId);
        assertThat(deliveries()).isOne();
        sender.dispatchNext();
        var linkOnly = new Announcement("100", EDIT.title(), "https://example.org/NEW", EDIT.publishedAt());
        batches.storeSteam(gameId, List.of(linkOnly));
        var twice = read(gameId);
        assertThat(twice.sourceUrl()).isEqualTo(linkOnly.url());
        assertThat(twice.revisionCount()).isEqualTo(2);
        assertThat(twice.previousTitle()).isNull();
        sender.dispatchNext();
        verify(discord, times(1)).send(any(), any(), any());
        verify(discord).send("Counter-Strike 2", EDIT.title(), EDIT.url());
        assertThat(db.queryForObject("SELECT status FROM notification_deliveries", String.class)).isEqualTo("SENT");
    }

    @Test
    void endfieldTopicOnlyChangesUpdateFiltersAndStaleLocalDataCannotRevertThem() throws Exception {
        long id = feed.games("엔드필드").getFirst().id();
        favorites.setFavorite(id, true);
        String url = EndfieldFeed.HOME + "/0740";
        var original = new Announcement("0740", "운영 안내", url, FIRST, List.of(EVENT));
        var revised = new Announcement("0740", original.title(), url, CHANGE, List.of(MAINTENANCE, CHARACTER));
        batches.storeEndfield("LOCAL", List.of(original));
        when(clock.instant()).thenReturn(CHANGE);
        assertThat(batches.storeEndfield("ALERTS", List.of(revised))).isZero();
        var after = read(id);
        assertThat(after.revisionCount()).isOne();
        assertThat(after.previousTitle()).isNull();
        batches.storeEndfield("LOCAL", List.of(original));
        assertThat(read(id)).isEqualTo(after);
        batches.storeEndfield("ALERTS", List.of(new Announcement("0740", original.title(), url,
                CHANGE.plusSeconds(60), List.of(CHARACTER, MAINTENANCE))));
        assertThat(read(id)).isEqualTo(after);
        assertThat(deliveries()).isZero();
        mvc.perform(get("/api/news?officialTopic=EVENT")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/news?officialTopic=CHARACTER")).andExpect(jsonPath("$[0].externalId").value("0740"));
        mvc.perform(get("/favorites")).andExpect(content().string(containsString("링크 또는 분류 변경")));
    }

    @Test
    void identicalRemoteCopyTakesPriorityWithoutInventingARevision() {
        long id = feed.games("엔드필드").getFirst().id();
        var local = new Announcement("0740", "이벤트", EndfieldFeed.HOME + "/0740", FIRST, List.of(EVENT));
        batches.storeEndfield("LOCAL", List.of(local));
        batches.storeEndfield("ALERTS", List.of(local));
        read(id);
        batches.storeEndfield("LOCAL", List.of(new Announcement("0740", "다른 제목", local.url(), FIRST, local.topics())));
        var unchanged = read(id);
        assertThat(unchanged.title()).isEqualTo(local.title());
        assertThat(unchanged.revisionCount()).isZero();
    }

    @Test
    void sameAppVersionCanBeCorrectedButStaleAndUnseenTiedVersionsAreIgnored() {
        batches.storeAppStoreRelease(gameId, ORIGINAL);
        when(clock.instant()).thenReturn(CHANGE);
        var fixed = new Announcement("100", "정정", EDIT.url(), ORIGINAL.publishedAt());
        assertThat(batches.storeAppStoreRelease(gameId, fixed)).isZero();
        var after = read(gameId);
        assertThat(after.title()).isEqualTo("정정");
        assertThat(after.revisionCount()).isOne();
        assertThat(batches.storeAppStoreRelease(gameId, new Announcement("100", "지연", ORIGINAL.url(),
                ORIGINAL.publishedAt().minusSeconds(1)))).isZero();
        assertThat(batches.storeAppStoreRelease(gameId, new Announcement("101", "다른 버전", ORIGINAL.url(),
                ORIGINAL.publishedAt()))).isZero();
        assertThat(read(gameId)).isEqualTo(after);
        assertThat(deliveries()).isZero();
    }
}
