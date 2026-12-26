package dev.gamepulse.external;

import java.time.Instant;
import java.util.List;

public interface SteamNewsClient {
    List<Announcement> fetch(long appId);

    record Announcement(String gid, String title, String url, Instant publishedAt) {}
}
