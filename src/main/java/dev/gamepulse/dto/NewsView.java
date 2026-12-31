package dev.gamepulse.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import dev.gamepulse.domain.KoreanTime;
import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.domain.SourceCheck;

import java.time.Instant;
import java.util.List;

public record NewsView(long id, long gameId, String gameName, Long steamAppId, String source, String externalId,
                       String title, String sourceUrl, Instant publishedAt, Instant collectedAt,
                       @JsonIgnore String officialTopics, Instant revisedAt, int revisionCount, String previousTitle,
                       SourceCheck sourceCheck, Instant sourceCheckedAt) {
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
        return KoreanTime.format(publishedAt);
    }

    public String revisedInSeoul() {
        return revisedAt == null ? null : KoreanTime.format(revisedAt);
    }

    public String checkedInSeoul() {
        return sourceCheckedAt == null ? null : KoreanTime.format(sourceCheckedAt);
    }
}
