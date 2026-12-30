package dev.gamepulse.controller;

import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.domain.SourceCheck;

import dev.gamepulse.dto.GameView;
import dev.gamepulse.dto.NewsView;
import dev.gamepulse.service.FavoriteService;
import dev.gamepulse.service.AppStoreHistoryService;
import dev.gamepulse.service.FeedService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class FeedApiController {
    private final FeedService feed;
    private final FavoriteService favorites;
    private final AppStoreHistoryService versions;

    public FeedApiController(FeedService feed, FavoriteService favorites, AppStoreHistoryService versions) {
        this.feed = feed;
        this.favorites = favorites;
        this.versions = versions;
    }

    @GetMapping("/games")
    public List<GameView> games(@RequestParam(defaultValue = "") @Size(max = 100) String q) {
        return feed.games(q);
    }

    @GetMapping("/games/{id}")
    public GameView game(@PathVariable @Positive long id) {
        return feed.game(id);
    }

    @GetMapping("/games/{id}/ios-versions")
    public AppStoreHistoryService.History versions(@PathVariable @Positive long id) {
        return versions.history(feed.game(id));
    }

    @GetMapping("/news")
    public List<NewsView> news(@RequestParam(required = false) @Positive Long gameId,
                               @RequestParam(required = false) NewsCategory officialTopic,
                               @RequestParam(defaultValue = "") @Size(max = 100) String q,
                               @RequestParam(defaultValue = "false") boolean favoritesOnly,
                               @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return feed.search(gameId, q, favoritesOnly, page, size, officialTopic).getContent();
    }

    @PostMapping("/news/{id}/source-check")
    public ResponseEntity<Void> record(@PathVariable @Positive long id, @RequestParam @Min(0) int revision,
                                       @RequestParam SourceCheck check) {
        return result(feed.recordSourceCheck(id, revision, check));
    }

    @DeleteMapping("/news/{id}/source-check")
    public ResponseEntity<Void> clear(@PathVariable @Positive long id, @RequestParam @Min(0) int revision) {
        return result(feed.recordSourceCheck(id, revision, null));
    }

    private ResponseEntity<Void> result(boolean updated) {
        return updated ? ResponseEntity.noContent().build() : ResponseEntity.status(HttpStatus.CONFLICT).build();
    }

    @GetMapping("/games/{id}/news")
    public List<NewsView> gameNews(@PathVariable @Positive long id,
                                   @RequestParam(required = false) NewsCategory officialTopic,
                                   @RequestParam(defaultValue = "") @Size(max = 100) String q,
                                   @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return feed.search(id, q, false, page, size, officialTopic).getContent();
    }

    @GetMapping("/favorites")
    public List<GameView> favorites() {
        return favorites.games();
    }

    @PostMapping("/favorites/{gameId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(@PathVariable @Positive long gameId) {
        favorites.setFavorite(gameId, true);
    }

    @DeleteMapping("/favorites/{gameId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable @Positive long gameId) {
        favorites.setFavorite(gameId, false);
    }
}
