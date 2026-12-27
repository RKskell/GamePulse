package dev.gamepulse.controller;

import dev.gamepulse.repository.DeliveryRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;

@RestController
public class HealthController {
    private final DeliveryRepository deliveries;
    private final Clock clock;
    private final boolean discordEnabled;

    public HealthController(DeliveryRepository deliveries, Clock clock,
                            @Value("${gamepulse.discord.enabled}") boolean discordEnabled) {
        this.deliveries = deliveries;
        this.clock = clock;
        this.discordEnabled = discordEnabled;
    }

    @GetMapping("/api/health")
    public ResponseEntity<Health> health() {
        var queue = deliveries.summary(clock.instant());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Health("UP", discordEnabled, queue));
    }

    public record Health(String status, boolean discordEnabled, DeliveryRepository.QueueSummary queue) {}
}
