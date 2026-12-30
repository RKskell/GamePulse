package dev.gamepulse.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.*;
import java.time.format.DateTimeFormatter;

public record GameEvent(long gameId, String gameName, String eventKey, String title, String sourceUrl,
                        LocalDate noticeDate, ZoneOffset serverOffset, Instant startsAt, LocalDate startsOn,
                        Instant endsAt, String endNote, @JsonIgnore boolean cancelled, @JsonIgnore long revision) {
    public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm").withZone(SEOUL);

    public EventState stateAt(Instant now) {
        if (cancelled) return EventState.CANCELLED;
        if (endsAt != null && !now.isBefore(endsAt)) return EventState.ENDED;
        if (startsAt != null) {
            if (now.isBefore(startsAt)) return EventState.UPCOMING;
        } else {
            LocalDate serverToday = now.atOffset(serverOffset).toLocalDate();
            if (serverToday.isBefore(startsOn)) return EventState.UPCOMING;
            if (serverToday.equals(startsOn)) return EventState.UNCERTAIN;
        }
        return endsAt == null ? EventState.UNCERTAIN : EventState.ONGOING;
    }

    // Use the published date for a date-only start. Never extend an unknown ending indefinitely.
    public LocalDate firstDay() {
        return startsAt == null ? startsOn : startsAt.atZone(SEOUL).toLocalDate();
    }

    public LocalDate lastDay() {
        return endsAt == null ? firstDay() : endsAt.minusNanos(1).atZone(SEOUL).toLocalDate();
    }

    public boolean includes(LocalDate date) {
        return !date.isBefore(firstDay()) && !date.isAfter(lastDay());
    }

    public String offsetLabel() {
        return serverOffset.equals(ZoneOffset.UTC) ? "+00:00" : serverOffset.getId();
    }

    public String startLabel() {
        return startsAt == null ? startsOn + " (서버 날짜 · 시각 미공개)" : TIME.format(startsAt);
    }

    public String endLabel() {
        return endsAt == null ? endNote : TIME.format(endsAt);
    }
}
