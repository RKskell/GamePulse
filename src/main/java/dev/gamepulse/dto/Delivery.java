package dev.gamepulse.dto;

public record Delivery(long id, int attempt, String gameName, String title, String sourceUrl) {}
