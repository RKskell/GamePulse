package dev.gamepulse.dto;

import dev.gamepulse.domain.NewsCategory;

import java.time.Instant;
import java.util.List;

public record Announcement(String externalId, String title, String url, Instant publishedAt,
                           List<NewsCategory> topics) {
    public Announcement(String externalId, String title, String url, Instant publishedAt) {
        this(externalId, title, url, publishedAt, List.of());
    }
}
