package dev.gamepulse;

import dev.gamepulse.external.SteamNewsClient;
import dev.gamepulse.external.SteamNewsClient.Announcement;
import dev.gamepulse.repository.NewsRepository;
import dev.gamepulse.service.FeedService;
import dev.gamepulse.service.NewsCollectionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gamepulse;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "gamepulse.steam.enabled=false",
        "gamepulse.discord.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class CollectionIntegrationTest {
    @Autowired NewsCollectionService collection;
    @Autowired NewsRepository news;
    @Autowired FeedService feed;
    @Autowired MockMvc mvc;
    @MockitoBean SteamNewsClient steam;

    private static final Announcement PATCH = new Announcement("100", "업데이트 <1>",
            "https://example.org/patch", Instant.parse("2026-01-01T16:30:00Z"));

    @Test
    void repeatedCollectionPreservesRowAndFirstCollectionTime() throws Exception {
        when(steam.fetch(730)).thenReturn(List.of(PATCH, PATCH));
        collection.collect();
        assertThat(news.count()).isOne();
        var first = feed.search(null, "", false, 0, 20).getContent();
        collection.collect();
        assertThat(news.count()).isOne();
        assertThat(feed.search(null, "", false, 0, 20).getContent()).isEqualTo(first);

        mvc.perform(get("/api/games")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].steamAppId").value(730));
        mvc.perform(get("/api/news")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].gameName").value("Counter-Strike 2"))
                .andExpect(jsonPath("$[0].publishedAt").value("2026-01-01T16:30:00Z"));
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("업데이트 &lt;1&gt;")))
                .andExpect(content().string(containsString("2026.01.02 01:30")));
    }

    @Test
    void sameGidOnDifferentGamesIsRetainedAndSortedByPublicationDate() throws Exception {
        when(steam.fetch(730)).thenReturn(List.of(PATCH));
        when(steam.fetch(570)).thenReturn(List.of(new Announcement("100", "Earlier",
                "https://example.org/earlier", PATCH.publishedAt().minusSeconds(60))));
        collection.collect();
        assertThat(news.count()).isEqualTo(2);
        mvc.perform(get("/api/news?size=1&page=1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Earlier"));
    }

    @Test
    void outageDoesNotBlockOtherGamesOrLoseExistingNews() {
        when(steam.fetch(730)).thenReturn(List.of(PATCH)).thenThrow(new ResourceAccessException("timeout"));
        when(steam.fetch(570)).thenReturn(List.<Announcement>of()).thenReturn(List.of(PATCH));
        collection.collect();
        collection.collect();
        assertThat(news.count()).isEqualTo(2);
    }

    @Test
    void validatesPaginationAndRendersEmptyFeed() throws Exception {
        mvc.perform(get("/api/news?page=-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/news?size=101")).andExpect(status().isBadRequest());
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("저장된 공지가 없습니다")));
    }
}
