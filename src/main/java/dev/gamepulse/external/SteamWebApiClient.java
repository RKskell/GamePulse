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
        return request(appId, HEAD_SIZE, null);
    }

    @Override
    public List<Announcement> fetchBefore(long appId, long endDate) {
        if (endDate <= 0 || endDate > 0xffff_ffffL) throw new IllegalArgumentException("Invalid Steam enddate");
        return request(appId, PAGE_SIZE, endDate);
    }

    private List<Announcement> request(long appId, int count, Long endDate) {
        Response response = http.get()
                .uri(builder -> {
                    builder.path("/ISteamNews/GetNewsForApp/v2/").queryParam("appid", appId)
                            .queryParam("count", count).queryParam("maxlength", 1)
                            .queryParam("feeds", FEED).queryParam("format", "json");
                    if (endDate != null) builder.queryParam("enddate", endDate);
                    return builder.build();
                })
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
        // A truncated full page must not look like the end of history after validation.
        if (response.appnews().newsitems().size() >= count && result.size() < count) {
            throw new RestClientException("Incomplete Steam page");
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
