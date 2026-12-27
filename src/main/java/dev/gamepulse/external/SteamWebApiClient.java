package dev.gamepulse.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import dev.gamepulse.dto.Announcement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Component
public class SteamWebApiClient implements SteamNewsClient {
    private static final Logger log = LoggerFactory.getLogger(SteamWebApiClient.class);
    private static final String FEED = "steam_community_announcements";
    private final RestClient http;

    public SteamWebApiClient(RestClient steamRestClient) {
        this.http = steamRestClient;
    }

    @Override
    public List<Announcement> fetch(long appId) {
        Response response = http.get()
                .uri("/ISteamNews/GetNewsForApp/v2/?appid={id}&count=20&maxlength=1&feeds={feed}&format=json",
                        appId, FEED)
                .retrieve().body(Response.class);
        if (response == null || response.appnews() == null || response.appnews().appid() != appId
                || response.appnews().newsitems() == null) {
            throw new RestClientException("Invalid appnews response");
        }

        List<Announcement> result = new ArrayList<>();
        for (Item item : response.appnews().newsitems()) {
            if (item == null || !item.isValid(appId)) {
                log.warn("Ignoring malformed Steam announcement for appId={}", appId);
                continue;
            }
            result.add(new Announcement(item.gid(), item.title().strip(), item.url(),
                    Instant.ofEpochSecond(item.date())));
        }
        if (result.isEmpty() && !response.appnews().newsitems().isEmpty()) {
            throw new RestClientException("No valid Steam announcements in non-empty response");
        }
        return result;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Response(AppNews appnews) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record AppNews(long appid, List<Item> newsitems) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Item(String gid, String title, String url, long date, Long appid, String feedname) {
        boolean isValid(long appId) {
            if ((appid != null && appid != appId) || (feedname != null && !FEED.equals(feedname))
                    || gid == null || !gid.matches("[0-9]{1,64}")
                    || title == null || title.isBlank() || title.length() > 512
                    || date <= 0 || date > 253402300799L || url == null || url.length() > 2048) {
                return false;
            }
            try {
                URI link = URI.create(url);
                return link.getHost() != null && link.getUserInfo() == null
                        && ("https".equalsIgnoreCase(link.getScheme()) || "http".equalsIgnoreCase(link.getScheme()));
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }
    }
}
