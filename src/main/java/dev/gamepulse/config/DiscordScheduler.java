package dev.gamepulse.config;

import dev.gamepulse.service.DeliveryService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "gamepulse.discord.enabled", havingValue = "true")
public class DiscordScheduler {
    private final DeliveryService service;

    public DiscordScheduler(DeliveryService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "5s")
    public void dispatch() {
        service.dispatchNext();
    }
}
