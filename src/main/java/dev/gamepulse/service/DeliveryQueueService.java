package dev.gamepulse.service;

import dev.gamepulse.dto.DeliveryQueue;
import dev.gamepulse.dto.DeliveryQueue.Scope;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.repository.DeliveryRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
public class DeliveryQueueService {
    private final DeliveryRepository deliveries;
    private final DiscordWebhookClient discord;
    private final Clock clock;
    private final boolean remindersEnabled;

    public DeliveryQueueService(DeliveryRepository deliveries, DiscordWebhookClient discord, Clock clock,
                                @Value("${gamepulse.discord.event-reminders.enabled}") boolean remindersEnabled) {
        this.deliveries = deliveries;
        this.discord = discord;
        this.clock = clock;
        this.remindersEnabled = remindersEnabled;
    }

    @Transactional(readOnly = true)
    public DeliveryQueue inspect(Scope scope, int page, int size) {
        var now = clock.instant();
        String destination = discord.destinationKey().orElse(null);
        boolean enabled = destination != null;
        var counts = deliveries.queueGroups(destination, now);
        var scopes = enabled ? List.of(Scope.CURRENT, Scope.PREVIOUS) : List.of(Scope.DISABLED);
        var groups = scopes.stream().map(key -> counts.getOrDefault(key,
                new DeliveryQueue.Group(key, 0, 0, 0, 0, null))).toList();
        var limit = enabled ? deliveries.limitedUntil(destination, now) : null;
        var items = deliveries.queueItems(destination, scope, size + 1, page * size);
        boolean hasNext = items.size() > size;
        return new DeliveryQueue(now, enabled, enabled && remindersEnabled, limit, groups, scope,
                hasNext ? items.subList(0, size) : items, page, hasNext);
    }
}
