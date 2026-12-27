package dev.gamepulse.config;

import dev.gamepulse.service.TrailerService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "gamepulse.youtube.enabled", havingValue = "true")
public class TrailerScheduler {
    private final TrailerService trailers;

    public TrailerScheduler(TrailerService trailers) {
        this.trailers = trailers;
    }

    @Scheduled(fixedDelayString = "6h")
    public void refresh() {
        trailers.refresh();
    }
}
