package dev.gamepulse.dto;

import dev.gamepulse.domain.GameEvent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.springframework.format.annotation.DateTimeFormat.ISO;

public record EventForm(
        @NotBlank @Size(max = 160) String title,
        @NotBlank @Size(max = 512) String sourceUrl,
        @NotNull @DateTimeFormat(iso = ISO.DATE) LocalDate noticeDate,
        @NotBlank @Size(max = 6) String offset,
        @NotNull @DateTimeFormat(iso = ISO.DATE) LocalDate startDate,
        @DateTimeFormat(iso = ISO.TIME) LocalTime startTime,
        @DateTimeFormat(iso = ISO.DATE) LocalDate endDate,
        @DateTimeFormat(iso = ISO.TIME) LocalTime endTime,
        @Size(max = 160) String endNote) {

    public static EventForm empty() {
        return new EventForm("", "", null, "+08:00", null, null, null, null, "");
    }

    public static EventForm from(GameEvent e) {
        var start = e.startsAt() == null ? null : e.startsAt().atOffset(e.serverOffset());
        var end = e.endsAt() == null ? null : e.endsAt().atOffset(e.serverOffset());
        return new EventForm(e.title(), e.sourceUrl(), e.noticeDate(), e.offsetLabel(),
                start == null ? e.startsOn() : start.toLocalDate(), start == null ? null : start.toLocalTime(),
                end == null ? null : end.toLocalDate(), end == null ? null : end.toLocalTime(), e.endNote());
    }
}
