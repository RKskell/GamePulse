package dev.gamepulse.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonIgnore;
import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.domain.SourceCheck;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.List;

public record NewsView(long id, long gameId, String gameName, Long steamAppId, String source, String externalId,
                       String title, String sourceUrl, Instant publishedAt, Instant collectedAt,
                       @JsonIgnore String officialTopics, Instant revisedAt, int revisionCount, String previousTitle,
                       SourceCheck sourceCheck, Instant sourceCheckedAt) {
    private static final DateTimeFormatter SEOUL_TIME = DateTimeFormatter
            .ofPattern("yyyy.MM.dd HH:mm", Locale.KOREA).withZone(ZoneId.of("Asia/Seoul"));

    @JsonProperty
    public NewsCategory category() {
        return categories().getFirst();
    }

    @JsonProperty
    public List<NewsCategory> categories() {
        return officialTopics == null ? List.of(NewsCategory.classify(source, title)) : NewsCategory.decode(officialTopics);
    }

    public String sourceLabel() {
        return switch (source) {
            case "ENDFIELD_KR" -> "엔드필드 공식 홈페이지";
            case "APP_STORE_KR" -> "App Store · KR";
            case "STEAM" -> "Steam";
            default -> source;
        };
    }

    public String publishedInSeoul() {
        return SEOUL_TIME.format(publishedAt);
    }

    public String revisedInSeoul() {
        return revisedAt == null ? null : SEOUL_TIME.format(revisedAt);
    }

    public String checkedInSeoul() {
        return sourceCheckedAt == null ? null : SEOUL_TIME.format(sourceCheckedAt);
    }
}
