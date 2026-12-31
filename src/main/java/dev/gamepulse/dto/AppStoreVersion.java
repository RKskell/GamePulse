package dev.gamepulse.dto;

import dev.gamepulse.domain.KoreanTime;

import java.time.Instant;
import java.time.LocalDate;

public record AppStoreVersion(String version, Origin origin, LocalDate storeDate, Instant publishedAt, Instant collectedAt) {
    public enum Origin { LOOKUP, STORE_HISTORY }

    public String dateLabel() {
        return publishedAt == null ? storeDate.toString().replace('-', '.') : KoreanTime.format(publishedAt) + " KST";
    }
}
