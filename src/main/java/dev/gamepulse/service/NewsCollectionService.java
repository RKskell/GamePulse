package dev.gamepulse.service;

import dev.gamepulse.dto.GameView;
import dev.gamepulse.external.SteamNewsClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.client.RestClientException;

@Service
public class NewsCollectionService {
    private static final Logger log = LoggerFactory.getLogger(NewsCollectionService.class);
    private final FeedService feed;
    private final SteamNewsClient steam;
    private final NewsBatchService batches;

    public NewsCollectionService(FeedService feed, SteamNewsClient steam, NewsBatchService batches) {
        this.feed = feed;
        this.steam = steam;
        this.batches = batches;
    }

    public void collect() {
        int processed = 0;
        int failed = 0;
        int inserted = 0;
        for (GameView game : feed.games()) {
            if (game.steamAppId() == null) {
                continue;
            }
            try {
                var items = steam.fetch(game.steamAppId());
                int added = batches.storeSteam(game.id(), items);
                processed++;
                inserted += added;
                log.info("Processed {} announcements for appId={}, added={}", items.size(), game.steamAppId(), added);
            } catch (RestClientException | DataAccessException | CannotCreateTransactionException ex) {
                failed++;
                log.warn("Collection failed for appId={} ({}), will retry next cycle",
                        game.steamAppId(), ex.getClass().getSimpleName());
            }
        }
        log.info("Steam collection finished games={} failed={} added={}", processed, failed, inserted);
    }
}
