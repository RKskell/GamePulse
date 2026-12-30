package dev.gamepulse.service;

import dev.gamepulse.domain.EventState;
import dev.gamepulse.domain.GameEvent;
import dev.gamepulse.dto.Delivery;
import dev.gamepulse.dto.DeliveryView;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.repository.DeliveryRepository;
import dev.gamepulse.repository.EventRepository;
import dev.gamepulse.repository.EventRepository.Deadline;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

@Service
public class DeadlineService {
    public record Item(GameEvent event, String message, boolean eligible, String reason) {}
    public record Preview(Instant asOf, boolean enabled, int configuredHours, int hours,
                          long eligibleCount, List<Item> items) {}

    private final EventRepository events;
    private final DeliveryRepository deliveries;
    private final NotificationPreferences preferences;
    private final DiscordWebhookClient discord;
    private final Clock clock;
    private final boolean enabled;
    private final int hours;

    public DeadlineService(EventRepository events, DeliveryRepository deliveries, NotificationPreferences preferences,
                           DiscordWebhookClient discord, Clock clock,
                           @Value("${gamepulse.discord.event-reminders.enabled}") boolean enabled,
                           @Value("${gamepulse.discord.event-reminders.hours}") int hours) {
        if (hours < 1 || hours > 168) throw new IllegalArgumentException("DISCORD_EVENT_REMINDER_HOURS must be 1..168");
        this.events = events;
        this.deliveries = deliveries;
        this.preferences = preferences;
        this.discord = discord;
        this.clock = clock;
        this.enabled = enabled;
        this.hours = hours;
    }

    @Transactional(readOnly = true)
    public Preview preview(Integer requestedHours) {
        int window = requestedHours == null ? hours : requestedHours;
        Instant now = clock.instant();
        var destination = discord.destinationKey();
        boolean limited = destination.isPresent() && deliveries.limited(destination.get(), now);
        var items = events.deadlines(now, now.plus(30, ChronoUnit.DAYS), destination.orElse(null), false)
                .stream().map(d -> evaluate(d, now, window, limited)).toList();
        return new Preview(now, enabled && destination.isPresent(), hours, window,
                items.stream().filter(Item::eligible).count(), items);
    }

    @Transactional
    public Optional<Delivery> claim(String destination) {
        if (!enabled) return Optional.empty();
        Instant now = clock.instant();
        deliveries.cancelObsoleteDeadlines(destination, now);
        if (deliveries.limited(destination, now)) return Optional.empty();
        for (var d : events.deadlines(now, now.plus(hours, ChronoUnit.HOURS), destination, true)) {
            if (d.nextAttempt() != null && !preferences.allowsEvent(d.categories())) {
                deliveries.cancelRetry(d.deliveryId());
                continue;
            }
            var item = evaluate(d, now, hours, false);
            if (!item.eligible()) continue;
            var e = item.event();
            long id = d.deliveryId() == null ? deliveries.enqueueDeadline(e, destination, now) : d.deliveryId();
            return deliveries.markSending(new Delivery(id, d.attempts() + 1, e.gameName(),
                    item.message(), e.sourceUrl()), now);
        }
        return Optional.empty();
    }

    private Item evaluate(Deadline d, Instant now, int window, boolean limited) {
        var event = d.event();
        String message = "[이벤트 마감] " + event.title() + " · " + event.endLabel() + " KST 종료";
        String reason;
        if (d.deliveryId() != null && (d.nextAttempt() == null || d.attempts() >= DeliveryService.MAX_ATTEMPTS)) {
            reason = DeliveryView.Status.valueOf(d.status()).label();
        } else if (!preferences.allowsEvent(d.categories())) {
            reason = "이벤트 알림 꺼짐";
        } else if (event.stateAt(now) != EventState.ONGOING) {
            reason = event.stateAt(now) == EventState.UPCOMING ? "시작 전" : "시작 시각 미확정";
        } else if (event.endsAt().isAfter(now.plus(window, ChronoUnit.HOURS))) {
            reason = "알림 시점 전";
        } else if (limited) {
            reason = "Discord 요청 제한";
        } else if (d.nextAttempt() != null && d.nextAttempt().isAfter(now)) {
            reason = "재시도 대기";
        } else {
            return new Item(event, message, true, d.deliveryId() == null ? "발송 대상" : "재시도 대상");
        }
        return new Item(event, message, false, reason);
    }
}
