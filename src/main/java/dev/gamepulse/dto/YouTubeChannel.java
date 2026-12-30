package dev.gamepulse.dto;

public record YouTubeChannel(long gameId, String gameName, String channelId) {
    public boolean valid() {
        return channelId != null && channelId.matches("UC[0-9A-Za-z_-]{22}");
    }
}
