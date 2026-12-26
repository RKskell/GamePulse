package dev.gamepulse.config;

import dev.gamepulse.service.NewsCollectionService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "gamepulse.steam.enabled", havingValue = "true")
public class SteamScheduler {
    private final NewsCollectionService collection;

    public SteamScheduler(NewsCollectionService collection) {
        this.collection = collection;
    }

    @Scheduled(fixedDelayString = "${gamepulse.steam.interval}")
    public void collect() {
        collection.collect();
    }
}
