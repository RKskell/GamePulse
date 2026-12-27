package dev.gamepulse.config;

import dev.gamepulse.service.NewsCollectionService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "gamepulse.app-store.enabled", havingValue = "true")
public class AppStoreScheduler {
    private final NewsCollectionService collection;

    public AppStoreScheduler(NewsCollectionService collection) {
        this.collection = collection;
    }

    @Scheduled(fixedDelayString = "${gamepulse.app-store.interval}")
    public void collect() {
        collection.collectAppStore();
    }
}
