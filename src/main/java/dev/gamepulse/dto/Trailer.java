package dev.gamepulse.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;

public record Trailer(long gameId, String gameName, String videoId, String title,
                      String category, Instant publishedAt) {
    public Trailer {
        if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) {
            throw new IllegalArgumentException("Invalid YouTube video ID");
        }
    }

    @JsonProperty
    public String watchUrl() {
        return "https://www.youtube.com/watch?v=" + videoId;
    }
}
