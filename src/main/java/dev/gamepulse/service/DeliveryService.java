package dev.gamepulse.service;

import dev.gamepulse.dto.Delivery;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.repository.DeliveryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@Service
public class DeliveryService {
    private static final Logger log = LoggerFactory.getLogger(DeliveryService.class);
    static final int MAX_ATTEMPTS = 3;
    private final DeadlineService deadlines;
    private final DeliveryRepository deliveries;
    private final DiscordWebhookClient discord;
    private final Clock clock;
    // One scheduler and one destination per app. Only the turn is local, never the delivery state.
    private boolean newsFirst;

    public DeliveryService(DeliveryRepository deliveries, DiscordWebhookClient discord, Clock clock,
                           DeadlineService deadlines) {
        this.deadlines = deadlines;
        this.deliveries = deliveries;
        this.discord = discord;
        this.clock = clock;
    }

    public void dispatchNext() {
        discord.destinationKey().flatMap(this::claimNext).ifPresent(this::send);
    }

    private synchronized Optional<Delivery> claimNext(String destination) {
        // Only a successful claim changes turns. A rate-limited poll must not consume a turn.
        if (newsFirst) {
            var news = deliveries.claim(destination, clock.instant(), MAX_ATTEMPTS);
            if (news.isPresent()) newsFirst = false;
            return news.or(() -> deadlines.claim(destination));
        }

        var reminder = deadlines.claim(destination);
        if (reminder.isPresent()) newsFirst = true;
        return reminder.or(() -> deliveries.claim(destination, clock.instant(), MAX_ATTEMPTS));
    }

    private void send(Delivery item) {
        DiscordWebhookClient.Result result;
        try {
            result = discord.send(item.gameName(), item.title(), item.sourceUrl());
        } catch (RuntimeException ex) {
            // Never propagate a client exception that could include the tokenized request URI.
            result = new DiscordWebhookClient.Result(DiscordWebhookClient.Outcome.UNKNOWN, "CLIENT_ERROR", 0);
        }
        Instant now = clock.instant();
        switch (result.outcome()) {
            case SENT -> deliveries.finish(item, "SENT", null, now, null, null);
            case UNKNOWN -> deliveries.finish(item, "UNKNOWN", result.errorCode(), null, null, null);
            case FAILED -> deliveries.finish(item, "FAILED", result.errorCode(), null, null, null);
            case RETRY -> {
                long delay = Math.max(item.attempt() == 1 ? 30 : 120, result.retryAfterSeconds());
                Instant retryAt = item.attempt() < MAX_ATTEMPTS ? now.plusSeconds(delay) : null;
                Instant limitedUntil = result.retryAfterSeconds() > 0 ? now.plusSeconds(result.retryAfterSeconds()) : null;
                deliveries.finish(item, "FAILED", result.errorCode(), null, retryAt, limitedUntil);
            }
        }
        if (result.errorCode() != null) {
            log.warn("Discord delivery id={} attempt={} result={}", item.id(), item.attempt(), result.errorCode());
        }
    }
}
