package dev.gamepulse.service;

import dev.gamepulse.dto.GameView;
import dev.gamepulse.external.SteamNewsClient;
import dev.gamepulse.repository.NewsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.time.Instant;

@Service
public class NewsCollectionService {
    private static final Logger log = LoggerFactory.getLogger(NewsCollectionService.class);
    private final FeedService feed;
    private final SteamNewsClient steam;
    private final NewsRepository news;

    public NewsCollectionService(FeedService feed, SteamNewsClient steam, NewsRepository news) {
        this.feed = feed;
        this.steam = steam;
        this.news = news;
    }

    public void collect() {
        for (GameView game : feed.games()) {
            if (game.steamAppId() == null) {
                continue;
            }
            try {
                var items = steam.fetch(game.steamAppId());
                for (var item : items) {
                    news.insertSteamNews(game.id(), item.gid(), item.title(), item.url(),
                            item.publishedAt(), Instant.now());
                }
                log.info("Processed {} announcements for appId={}", items.size(), game.steamAppId());
            } catch (RestClientException | DataAccessException ex) {
                log.warn("Collection failed for appId={} ({}), will retry next cycle",
                        game.steamAppId(), ex.getClass().getSimpleName());
            }
        }
    }
}
