package dev.gamepulse.external;

import dev.gamepulse.dto.Announcement;

import java.util.List;

public interface SteamNewsClient {
    int HEAD_SIZE = 20;
    int PAGE_SIZE = 50;

    List<Announcement> fetch(long appId);

    List<Announcement> fetchBefore(long appId, long endDate);
}
