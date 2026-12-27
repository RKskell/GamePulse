package dev.gamepulse.dto;

import java.time.Instant;

public record Announcement(String externalId, String title, String url, Instant publishedAt) {}
