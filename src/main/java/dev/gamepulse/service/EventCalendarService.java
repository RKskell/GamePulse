package dev.gamepulse.service;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import dev.gamepulse.domain.EventState;
import dev.gamepulse.domain.GameEvent;
import dev.gamepulse.domain.KoreanTime;
import dev.gamepulse.repository.EventRepository;
import org.springframework.stereotype.Service;

import java.time.*;
import java.util.Comparator;
import java.util.List;

@Service
public class EventCalendarService {
    public record Entry(@JsonUnwrapped GameEvent event, EventState state) {}
    public record Day(int number, boolean today, long count) {}
    public record Calendar(YearMonth month, LocalDate today, Integer day, List<Day> days, List<Entry> events) {}
    public static class InvalidDate extends RuntimeException {}

    private final Clock clock;
    private final EventRepository events;
    private final FeedService feed;

    public EventCalendarService(Clock clock, EventRepository events, FeedService feed) {
        this.clock = clock;
        this.events = events;
        this.feed = feed;
    }

    public Calendar calendar(String requested, Integer day, Long gameId, EventState state) {
        Instant now = clock.instant();
        LocalDate today = now.atZone(KoreanTime.ZONE).toLocalDate();
        YearMonth month;
        try {
            month = requested == null ? YearMonth.from(today) : YearMonth.parse(requested);
        } catch (DateTimeException ex) {
            throw new InvalidDate();
        }
        if (month.getYear() < 1900 || month.getYear() > 9998 || (day != null && !month.isValidDay(day))) {
            throw new InvalidDate();
        }
        if (gameId != null) feed.game(gameId);
        var entries = events.inMonth(month, gameId).stream()
                .map(e -> new Entry(e, e.stateAt(now)))
                .filter(e -> state == null || state == e.state())
                .sorted(Comparator.comparing(Entry::state)
                        .thenComparing(e -> e.event().firstDay())
                        .thenComparing(e -> e.event().startsAt(), Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(e -> e.event().gameId()).thenComparing(e -> e.event().eventKey()))
                .toList();
        var days = month.atDay(1).datesUntil(month.plusMonths(1).atDay(1))
                .map(date -> new Day(date.getDayOfMonth(), date.equals(today),
                        entries.stream().filter(e -> e.event().includes(date)).count())).toList();
        var selected = day == null ? entries : entries.stream().filter(e -> e.event().includes(month.atDay(day))).toList();
        return new Calendar(month, today, day, days, selected);
    }
}
