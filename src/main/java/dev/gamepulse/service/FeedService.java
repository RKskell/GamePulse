package dev.gamepulse.service;

import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.domain.SourceCheck;
import dev.gamepulse.dto.GameView;
import dev.gamepulse.dto.NewsSearch;
import dev.gamepulse.dto.NewsView;
import dev.gamepulse.repository.GameRepository;
import dev.gamepulse.repository.NewsRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class FeedService {
    private final GameRepository games;
    private final NewsRepository news;
    private final Clock clock;

    public FeedService(GameRepository games, NewsRepository news, Clock clock) {
        this.games = games;
        this.news = news;
        this.clock = clock;
    }

    @Transactional
    public boolean recordSourceCheck(long id, int revision, SourceCheck check) {
        return news.recordSourceCheck(id, revision, check, check == null ? null : clock.instant()) == 1;
    }

    public List<GameView> games() {
        return games.findAllByOrderByNameAsc();
    }

    public List<GameView> games(String q) {
        return q.isBlank() ? games() : games.findByNameContainingIgnoreCaseOrderByNameAsc(q.strip());
    }

    public GameView game(long id) {
        return games.findGameById(id).orElseThrow(GameNotFoundException::new);
    }

    public Slice<NewsView> search(Long gameId, String q, boolean favoritesOnly, int page, int size) {
        return search(gameId, new NewsSearch(q, page, null, null), favoritesOnly, size, null);
    }

    public Slice<NewsView> search(Long gameId, NewsSearch filters, boolean favoritesOnly, int size,
                                  NewsCategory officialTopic) {
        if (gameId != null) {
            game(gameId);
        }
        return news.search(gameId, filters.q().strip(), favoritesOnly, officialTopic == null ? null : officialTopic.name(),
                filters.uncheckedOnly(), filters.result(), filters.exclusiveEnd(), PageRequest.of(filters.page(), size));
    }
}
