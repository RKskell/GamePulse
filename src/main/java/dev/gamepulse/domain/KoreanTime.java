package dev.gamepulse.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class KoreanTime {
    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter
            .ofPattern("yyyy.MM.dd HH:mm", Locale.KOREA).withZone(ZONE);
    private static final DateTimeFormatter WITH_SECONDS = DateTimeFormatter
            .ofPattern("yyyy.MM.dd HH:mm:ss", Locale.KOREA).withZone(ZONE);

    private KoreanTime() {}

    public static String format(Instant instant) {
        return DISPLAY.format(instant);
    }

    public static String formatWithSeconds(Instant instant) {
        return WITH_SECONDS.format(instant);
    }

    public static Instant startOfDay(LocalDate day) {
        return day.atStartOfDay(ZONE).toInstant();
    }
}
