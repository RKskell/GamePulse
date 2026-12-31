package dev.gamepulse;

import dev.gamepulse.dto.Announcement;
import dev.gamepulse.dto.CollectionView;
import dev.gamepulse.external.EndfieldFeedClient;
import dev.gamepulse.external.SteamNewsClient;
import dev.gamepulse.repository.CollectionStatusRepository;
import dev.gamepulse.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static dev.gamepulse.domain.CollectionSource.*;
import static dev.gamepulse.dto.CollectionView.State.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${GAMEPULSE_TEST_DB_URL:jdbc:h2:mem:collectionStatus;MODE=MySQL;DATABASE_TO_LOWER=TRUE}",
        "spring.datasource.username=${GAMEPULSE_TEST_DB_USERNAME:sa}",
        "spring.datasource.password=${GAMEPULSE_TEST_DB_PASSWORD:}",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false",
        "gamepulse.endfield.feed-url="
})
@AutoConfigureMockMvc
@Transactional
class CollectionStatusIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-28T23:20:00Z");
    private static final Duration HOUR = Duration.ofHours(1);
    @Autowired CollectionStatusRepository results;
    @Autowired CollectionMonitor monitor;
    @Autowired NewsCollectionService collector;
    @Autowired FeedService feed;
    @Autowired NewsBatchService batches;
    @Autowired EndfieldNoticeService notices;
    @Autowired MockMvc mvc;
    @MockitoBean SteamNewsClient steam;
    @MockitoBean Clock clock;
    @MockitoSpyBean CollectionStatusService statusService;

    private CollectionStatusService enabled(EndfieldNoticeService inputs) {
        return new CollectionStatusService(feed, inputs, results, clock, true, HOUR, true, HOUR, true, HOUR);
    }

    private CollectionView counterStrike() {
        return enabled(notices).list().stream().filter(r -> r.gameName().equals("Counter-Strike 2")).findFirst().orElseThrow();
    }

    @Test
    void distinguishesFailureFromEmptySuccessAndRecoversWithoutReinserting() throws Exception {
        when(clock.instant()).thenReturn(NOW);
        when(steam.fetch(730)).thenReturn(List.of(new Announcement("one", "Patch", "https://example.org", NOW)))
                .thenThrow(new ResourceAccessException("secret-url"))
                .thenThrow(new ResourceAccessException("secret-url"))
                .thenReturn(List.of(new Announcement("one", "Patch", "https://example.org", NOW)));
        assertThat(counterStrike().state()).isEqualTo(WAITING);
        collector.collect();
        assertThat(counterStrike().addedCount()).isOne();
        when(clock.instant()).thenReturn(NOW.plusSeconds(100));
        collector.collect();
        collector.collect();
        var failed = counterStrike();
        assertThat(failed.state()).isEqualTo(FAILED);
        assertThat(failed.consecutiveFailures()).isEqualTo(2);
        assertThat(failed.lastSuccessAt()).isEqualTo(NOW);
        assertThat(failed.lastAttemptAt()).isEqualTo(NOW.plusSeconds(100));
        assertThat(failed.addedCount()).isNull();
        assertThat(enabled(notices).list()).filteredOn(r -> r.gameName().equals("Dota 2"))
                .singleElement().satisfies(row -> assertThat(row.state()).isEqualTo(SUCCESS));
        mvc.perform(get("/collections")).andExpect(status().isOk())
                .andExpect(content().string(containsString("2026.12.29 08:20")))
                .andExpect(content().string(containsString("2회")));
        mvc.perform(get("/api/collections")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("secret-url"))))
                .andExpect(jsonPath("$[0].state").value("DISABLED"))
                .andExpect(jsonPath("$[0].consecutiveFailures").value(2))
                .andExpect(jsonPath("$[0].lastSuccessAt").value(NOW.toString()));
        collector.collect();
        var recovered = counterStrike();
        assertThat(recovered.state()).isEqualTo(SUCCESS);
        assertThat(recovered.addedCount()).isZero();
        assertThat(recovered.consecutiveFailures()).isZero();
        when(clock.instant()).thenReturn(recovered.lastSuccessAt().plusSeconds(7201));
        assertThat(counterStrike().state()).isEqualTo(STALE);
    }

    @Test
    void localAndRemoteHaveIndependentResultsEvenOnFirstRemoteFailure() throws Exception {
        when(clock.instant()).thenReturn(NOW);
        var client = mock(EndfieldFeedClient.class);
        when(client.remote(anyString())).thenThrow(new IOException("failed")).thenReturn(List.of());
        var inputs = spy(new EndfieldNoticeService(batches, client, monitor, feed, "mock", true));
        doReturn(true).when(inputs).hasLocal();
        inputs.collect();
        var rows = enabled(inputs).list();
        assertThat(rows).filteredOn(r -> r.source() == ENDFIELD_LOCAL).singleElement()
                .satisfies(local -> assertThat(local.state()).isEqualTo(SUCCESS));
        assertThat(rows).filteredOn(r -> r.source() == ENDFIELD_ALERTS).singleElement().satisfies(remote -> {
            assertThat(remote.state()).isEqualTo(FAILED);
            assertThat(remote.lastSuccessAt()).isNull();
            assertThat(remote.consecutiveFailures()).isOne();
        });
        inputs.collect();
        assertThat(enabled(inputs).list()).filteredOn(r -> r.source() == ENDFIELD_ALERTS).singleElement()
                .satisfies(remote -> assertThat(remote.state()).isEqualTo(SUCCESS));
        assertThat(enabled(notices).list()).filteredOn(r -> r.source() == ENDFIELD_ALERTS).singleElement()
                .satisfies(remote -> assertThat(remote.state()).isEqualTo(UNCONFIGURED));
    }

    @Test
    void filtersTheSameSnapshotByFailureAndDelayWithoutStartingCollection() throws Exception {
        when(clock.instant()).thenReturn(NOW);
        long cs = feed.games("Counter").getFirst().id();
        long dota = feed.games("Dota").getFirst().id();
        long endfield = feed.games("엔드필드").getFirst().id();
        Instant old = NOW.minusSeconds(7201);
        results.success(cs, STEAM, old, old, 1);
        results.failure(cs, STEAM, NOW);
        results.success(dota, STEAM, old, old, 0);
        results.success(endfield, APP_STORE_KR, NOW.minusSeconds(7200), NOW.minusSeconds(7200), 0);
        results.failure(endfield, ENDFIELD_ALERTS, NOW);

        var snapshot = enabled(notices).list();
        assertThat(snapshot).filteredOn(r -> r.source() == ENDFIELD_ALERTS).singleElement()
                .satisfies(r -> assertThat(r.state()).isEqualTo(UNCONFIGURED));
        assertThat(snapshot).filteredOn(r -> r.gameId() == endfield && r.source() == APP_STORE_KR)
                .singleElement().satisfies(r -> assertThat(r.state()).isEqualTo(SUCCESS));
        doReturn(snapshot).when(statusService).list();

        String html = mvc.perform(get("/collections?state=FAILED")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Counter-Strike 2")))
                .andExpect(content().string(not(containsString("Dota 2"))))
                .andExpect(content().string(containsString("href=\"/collections?state=FAILED\">새로고침")))
                .andReturn().getResponse().getContentAsString();
        assertThat(html.replaceAll("\\s+", " "))
                .contains("aria-current=\"page\" data-filter=\"FAILED\"")
                .contains("<span>전체</span> <strong>" + snapshot.size() + "</strong>")
                .contains("<span>실패·지연</span> <strong>2</strong>")
                .contains("<span>실패</span> <strong>1</strong>")
                .contains("<span>지연</span> <strong>1</strong>");
        verify(statusService, times(1)).list();
        mvc.perform(get("/api/collections?state=ISSUES")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].gameId").value(cs))
                .andExpect(jsonPath("$[1].gameId").value(dota));
        mvc.perform(get("/api/collections?state=FAILED"))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].state").value("FAILED"));
        mvc.perform(get("/api/collections?state=STALE"))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].state").value("STALE"));
        verifyNoInteractions(steam);
    }

    @Test
    void disabledInputsWithOldFailuresDoNotCountAsIssuesAndInvalidFiltersReturn400() throws Exception {
        when(clock.instant()).thenReturn(NOW);
        results.failure(feed.games("Counter").getFirst().id(), STEAM, NOW);
        mvc.perform(get("/collections?state=ISSUES")).andExpect(status().isOk())
                .andExpect(content().string(containsString("실패·지연 상태인 수집 대상이 없습니다.")))
                .andExpect(content().string(containsString("전체 수집 상태 보기")))
                .andExpect(content().string(not(containsString("등록된 수집 대상이 없습니다."))));
        mvc.perform(get("/api/collections?state=ISSUES")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/collections?state=ALL")).andExpect(jsonPath("$[0].state").value("DISABLED"));
        mvc.perform(get("/collections?state=bad")).andExpect(status().isBadRequest()).andExpect(view().name("error"));
        mvc.perform(get("/api/collections?state=bad")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void monitoringFailureDoesNotRetryOrChangeTheCollectionResult() {
        when(clock.instant()).thenReturn(NOW);
        var unavailable = mock(CollectionStatusRepository.class);
        doThrow(new DataAccessResourceFailureException("offline")).when(unavailable).success(1, STEAM, NOW, NOW, 2);
        var tracking = new CollectionMonitor(unavailable, clock);
        assertThat(tracking.run(1, STEAM, () -> 2)).isEqualTo(2);
        verify(unavailable).success(1, STEAM, NOW, NOW, 2);
        verifyNoMoreInteractions(unavailable);
    }
}
