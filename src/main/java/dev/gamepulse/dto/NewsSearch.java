package dev.gamepulse.dto;

import dev.gamepulse.domain.KoreanTime;
import dev.gamepulse.domain.SourceCheck;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;

public record NewsSearch(@Size(max = 100) String q, @Min(0) @Max(1000000) Integer page,
                         String sourceCheck, @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkedThrough) {
    public NewsSearch {
        if (q == null) q = "";
        if (page == null) page = 0;
        if (sourceCheck != null && sourceCheck.isBlank()) sourceCheck = null;
    }

    // UNCHECKED is a query option, never an observation that can be saved.
    public boolean uncheckedOnly() {
        return "UNCHECKED".equals(sourceCheck);
    }

    @AssertTrue
    public boolean isValidReview() {
        if (uncheckedOnly()) return checkedThrough == null;
        if (checkedThrough != null && (checkedThrough.getYear() < 1900 || checkedThrough.getYear() > 9998)) return false;
        return sourceCheck == null || Arrays.stream(SourceCheck.values()).anyMatch(s -> s.name().equals(sourceCheck));
    }

    public SourceCheck result() {
        return sourceCheck == null || uncheckedOnly() ? null : SourceCheck.valueOf(sourceCheck);
    }

    public Instant exclusiveEnd() {
        return checkedThrough == null ? null : KoreanTime.startOfDay(checkedThrough.plusDays(1));
    }

    public boolean reviewing() {
        return sourceCheck != null || checkedThrough != null;
    }
}
