package dev.gamepulse.domain;

// Unix seconds. Steam's enddate is exclusive, while since is inclusive.
public record SteamRecovery(long since, long before) {}
