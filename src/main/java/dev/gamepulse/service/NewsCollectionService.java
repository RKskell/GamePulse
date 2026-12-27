package dev.gamepulse.service;

import dev.gamepulse.dto.GameView;
import dev.gamepulse.external.SteamNewsClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

@Service
public class NewsCollectionService {
    private static final Logger log = LoggerFactory.getLogger(NewsCollectionService.class);
    private final FeedService feed;
    private final SteamNewsClient steam;
    private final SteamBatchService batches;

    public NewsCollectionService(FeedService feed, SteamNewsClient steam, SteamBatchService batches) {
        this.feed = feed;
        this.steam = steam;
        this.batches = batches;
    }

    public void collect() {
        for (GameView game : feed.games()) {
            if (game.steamAppId() == null) {
                continue;
            }
            try {
                var items = steam.fetch(game.steamAppId());
                int added = batches.store(game.id(), items);
                log.info("Processed {} announcements for appId={}, added={}", items.size(), game.steamAppId(), added);
            } catch (RestClientException | DataAccessException ex) {
                log.warn("Collection failed for appId={} ({}), will retry next cycle",
                        game.steamAppId(), ex.getClass().getSimpleName());
            }
        }
    }
}
