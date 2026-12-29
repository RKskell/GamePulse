package dev.gamepulse.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record AppStoreVersion(String version, Origin origin, LocalDate storeDate, Instant publishedAt, Instant collectedAt) {
    public enum Origin { LOOKUP, STORE_HISTORY }

    private static final DateTimeFormatter KST = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")
            .withZone(ZoneId.of("Asia/Seoul"));

    public String dateLabel() {
        return publishedAt == null ? storeDate.toString().replace('-', '.') : KST.format(publishedAt) + " KST";
    }
}
