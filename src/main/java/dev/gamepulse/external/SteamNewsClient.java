package dev.gamepulse.external;

import dev.gamepulse.dto.Announcement;

import java.util.List;

public interface SteamNewsClient {
    List<Announcement> fetch(long appId);
}
