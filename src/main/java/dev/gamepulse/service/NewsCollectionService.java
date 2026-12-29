package dev.gamepulse.service;

import dev.gamepulse.domain.CollectionSource;
import dev.gamepulse.dto.GameView;
import dev.gamepulse.external.AppStoreClient;
import dev.gamepulse.external.SteamNewsClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.function.Function;
import java.util.function.ToIntBiFunction;

@Service
public class NewsCollectionService {
    private static final Logger log = LoggerFactory.getLogger(NewsCollectionService.class);
    private final FeedService feed;
    private final SteamNewsClient steam;
    private final AppStoreClient appStore;
    private final NewsBatchService batches;
    private final CollectionMonitor monitor;

    public NewsCollectionService(FeedService feed, SteamNewsClient steam, AppStoreClient appStore,
                                 NewsBatchService batches, CollectionMonitor monitor) {
        this.feed = feed;
        this.steam = steam;
        this.appStore = appStore;
        this.batches = batches;
        this.monitor = monitor;
    }

    public void collect() {
        collect(CollectionSource.STEAM, GameView::steamAppId, (id, appId) -> {
            var items = steam.fetch(appId);
            int added = batches.storeSteam(id, items);
            log.info("Processed {} announcements for appId={}, added={}", items.size(), appId, added);
            return added;
        });
    }

    public void collectAppStore() {
        collect(CollectionSource.APP_STORE_KR, GameView::appStoreId,
                (id, appId) -> batches.storeAppStoreRelease(id, appStore.fetch(appId)));
    }

    private void collect(CollectionSource source, Function<GameView, Long> appIdOf, ToIntBiFunction<Long, Long> sync) {
        int processed = 0;
        int failed = 0;
        long inserted = 0;
        for (GameView game : feed.games()) {
            Long appId = appIdOf.apply(game);
            if (appId == null) {
                continue;
            }
            int added = monitor.run(game.id(), source, () -> sync.applyAsInt(game.id(), appId));
            if (added >= 0) {
                inserted += added;
                processed++;
            } else {
                failed++;
            }
        }
        log.info("{} collection finished games={} failed={} added={}", source, processed, failed, inserted);
    }
}
