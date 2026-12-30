package dev.gamepulse;

import dev.gamepulse.external.SteamNewsClient;
import dev.gamepulse.repository.NewsRepository;
import dev.gamepulse.service.FeedService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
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
class BrowseIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired FeedService feed;
    @Autowired NewsRepository news;
    @MockitoBean SteamNewsClient steam;

    private long cs;
    private long dota;

    @BeforeEach
    void seed() {
        cs = feed.games("Counter").getFirst().id();
        dota = feed.games("Dota").getFirst().id();
        insert(cs, 1, "Patch 100%");
        insert(cs, 2, "Weekend event");
        insert(dota, 3, "Patch 20");
    }

    private void insert(long gameId, int id, String title) {
        news.insertNews(gameId, "STEAM", Integer.toString(id), title, "https://example.org/" + id,
                Instant.ofEpochSecond(1700000000L + id), Instant.now(), null, false);
    }

    @Test
    void searchesForLiteralSubstringsAndCombinesGameAndTitleFilters() throws Exception {
        mvc.perform(get("/api/games").param("q", "  DoTa "))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(dota));
        mvc.perform(get("/api/games/{id}", cs)).andExpect(jsonPath("$.steamAppId").value(730));
        mvc.perform(get("/api/news").param("gameId", Long.toString(cs)).param("q", " patch "))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Patch 100%"));
        mvc.perform(get("/api/news").param("q", "%")).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/games/{id}/news", dota))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Patch 20"));
    }

    @Test
    void repeatWritesAreIdempotentAndOnlyAffectTheLocalFavoriteList() throws Exception {
        mvc.perform(get("/favorites")).andExpect(content().string(containsString("아직 관심 게임이 없습니다")));
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/favorites/{id}", cs)).andExpect(status().isNoContent());
        }
        mvc.perform(get("/api/favorites")).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(cs));
        mvc.perform(get("/api/news?favoritesOnly=true")).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/favorites")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Patch 100%")))
                .andExpect(content().string(not(containsString("Patch 20"))));
        for (int i = 0; i < 2; i++) {
            mvc.perform(delete("/api/favorites/{id}", cs)).andExpect(status().isNoContent());
        }
        mvc.perform(get("/api/news?favoritesOnly=true")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/news")).andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void htmlSearchDetailsAndFavoriteFormsRoundTrip() throws Exception {
        mvc.perform(get("/games?q=counter")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Counter-Strike 2")))
                .andExpect(content().string(not(containsString("Dota 2"))));
        mvc.perform(post("/games/{id}/favorite", cs).param("enabled", "true")
                        .param("from", "games").param("q", "counter").header("Origin", "http://localhost"))
                .andExpect(redirectedUrl("/games?q=counter"));
        mvc.perform(get("/games/{id}", cs)).andExpect(status().isOk())
                .andExpect(content().string(containsString("관심 해제")))
                .andExpect(content().string(containsString("Weekend event")))
                .andExpect(content().string(not(containsString("Patch 20"))));
        mvc.perform(post("/games/{id}/favorite", cs).param("enabled", "false").param("from", "favorites"))
                .andExpect(redirectedUrl("/favorites"));
        mvc.perform(get("/api/favorites")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void paginationPreservesFiltersAndExcludesUnrelatedGames() throws Exception {
        for (int i = 4; i < 24; i++) {
            insert(cs, i, "Patch " + i);
        }
        mvc.perform(get("/?q=Patch&gameId={id}", cs))
                .andExpect(content().string(containsString("q=Patch&amp;gameId=" + cs + "&amp;page=1")))
                .andExpect(content().string(not(containsString("Patch 100%"))));
        mvc.perform(get("/?q=Patch&gameId={id}&page=1", cs))
                .andExpect(content().string(containsString("Patch 100%")))
                .andExpect(content().string(not(containsString("Patch 20"))));
    }

    @Test
    void invalidInputAndUnknownGamesYieldUsefulErrors() throws Exception {
        mvc.perform(get("/api/news").param("q", "가".repeat(101)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        mvc.perform(get("/api/news?gameId=0")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/favorites/999999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(get("/games/999999")).andExpect(status().isNotFound()).andExpect(view().name("error"));
        mvc.perform(get("/?page=abc")).andExpect(status().isBadRequest()).andExpect(view().name("error"));
        mvc.perform(get("/api/favorites")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void trailersCoverEveryGameAndSupportFavoritesAndSearch() throws Exception {
        long endfield = feed.games("엔드필드").getFirst().id();
        mvc.perform(get("/api/trailers")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(14))
                .andExpect(jsonPath("$[0].watchUrl").value("https://www.youtube.com/watch?v=qZijew4BVvs"));
        mvc.perform(get("/trailers").param("gameId", Long.toString(endfield)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-video=\"qZijew4BVvs\"")))
                .andExpect(content().string(containsString("data-channel=\"UCIf9gYpmmIJV7flBhUhuqYQ\"")))
                .andExpect(content().string(containsString("role=\"status\"")))
                .andExpect(content().string(containsString("href=\"https://www.youtube.com/watch?v=qZijew4BVvs\"")))
                .andExpect(content().string(not(containsString("data-video=\"nSE38xjMLqE\""))))
                .andExpect(content().string(not(containsString("<iframe"))));
        mvc.perform(get("/games/{id}", endfield)).andExpect(status().isOk())
                .andExpect(content().string(containsString("https://endfield.gryphline.com/ko-kr/news")));
        mvc.perform(post("/api/favorites/{id}", endfield)).andExpect(status().isNoContent());
        mvc.perform(get("/api/trailers?favoritesOnly=true")).andExpect(jsonPath("$.length()").value(3));
        mvc.perform(get("/api/trailers?q=ENDfield&favoritesOnly=true")).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/trailers?gameId=-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/trailers?gameId=99999")).andExpect(status().isNotFound());
    }

    @Test
    void healthReportsOnlyQueueTotalsAndConfiguration() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("""
                        {"status":"UP","discordEnabled":false,"queue":{
                          "scheduled":0,"sending":0,"failed":0,"unknown":0,"oldestDueSeconds":null}}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    void unknownPathsAndUnsupportedMethodsHaveConsistentErrors() throws Exception {
        mvc.perform(get("/api/absent")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404)).andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(get("/absent")).andExpect(status().isNotFound()).andExpect(view().name("error"));
        mvc.perform(post("/api/games")).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.status").value(405));
    }

    @Test
    void foreignOriginsCannotChangeFavorites() throws Exception {
        mvc.perform(post("/games/{id}/favorite", cs).param("enabled", "true")
                .header("Origin", "https://example.org")).andExpect(status().isForbidden());
        mvc.perform(post("/api/favorites/{id}", cs).header("Origin", "https://example.org"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/favorites")).andExpect(jsonPath("$.length()").value(0));
    }
}
