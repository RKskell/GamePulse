package dev.gamepulse.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.gamepulse.domain.NewsCategory;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public record NewsView(long id, long gameId, String gameName, Long steamAppId, String source, String externalId,
                       String title, String sourceUrl, Instant publishedAt, Instant collectedAt) {
    private static final DateTimeFormatter SEOUL_TIME = DateTimeFormatter
            .ofPattern("yyyy.MM.dd HH:mm", Locale.KOREA).withZone(ZoneId.of("Asia/Seoul"));

    @JsonProperty
    public NewsCategory category() {
        return NewsCategory.classify(source, title);
    }

    public String publishedInSeoul() {
        return SEOUL_TIME.format(publishedAt);
    }
}
