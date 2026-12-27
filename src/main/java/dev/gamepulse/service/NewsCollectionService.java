package dev.gamepulse.service;

import dev.gamepulse.dto.GameView;
import dev.gamepulse.external.AppStoreClient;
import dev.gamepulse.external.SteamNewsClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.client.RestClientException;

import java.util.function.Function;
import java.util.function.LongBinaryOperator;

@Service
public class NewsCollectionService {
    private static final Logger log = LoggerFactory.getLogger(NewsCollectionService.class);
    private final FeedService feed;
    private final SteamNewsClient steam;
    private final AppStoreClient appStore;
    private final NewsBatchService batches;

    public NewsCollectionService(FeedService feed, SteamNewsClient steam, AppStoreClient appStore,
                                 NewsBatchService batches) {
        this.feed = feed;
        this.steam = steam;
        this.appStore = appStore;
        this.batches = batches;
    }

    public void collect() {
        collect("Steam", GameView::steamAppId, (id, appId) -> {
            var items = steam.fetch(appId);
            int added = batches.storeSteam(id, items);
            log.info("Processed {} announcements for appId={}, added={}", items.size(), appId, added);
            return added;
        });
    }

    public void collectAppStore() {
        collect("App Store", GameView::appStoreId,
                (id, appId) -> batches.storeAppStoreRelease(id, appStore.fetch(appId)));
    }

    private void collect(String source, Function<GameView, Long> appIdOf, LongBinaryOperator sync) {
        int processed = 0;
        int failed = 0;
        long inserted = 0;
        for (GameView game : feed.games()) {
            Long appId = appIdOf.apply(game);
            if (appId == null) {
                continue;
            }
            try {
                inserted += sync.applyAsLong(game.id(), appId);
                processed++;
            } catch (RestClientException | DataAccessException | CannotCreateTransactionException ex) {
                failed++;
                log.warn("{} collection failed for appId={} ({}), will retry next cycle",
                        source, appId, ex.getClass().getSimpleName());
            }
        }
        log.info("{} collection finished games={} failed={} added={}", source, processed, failed, inserted);
    }
}
