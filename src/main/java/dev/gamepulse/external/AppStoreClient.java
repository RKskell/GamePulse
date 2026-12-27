package dev.gamepulse.external;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.gamepulse.dto.Announcement;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;

@Component
public class AppStoreClient {
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    public AppStoreClient(ObjectMapper json) {
        this.json = json;
    }

    public Announcement fetch(long appId) {
        var uri = URI.create("https://itunes.apple.com/lookup?id=" + appId + "&country=kr");
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).GET().build();
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new RestClientException("App Store HTTP " + response.statusCode());
            }
            return parse(appId, response.body());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new RestClientException("App Store interrupted");
        } catch (IOException ex) {
            throw new RestClientException("App Store unavailable");
        }
    }

    public Announcement parse(long appId, String body) {
        try {
            var results = json.readTree(body).path("results");
            var item = results.path(0);
            String version = item.path("version").asText("");
            if (!results.isArray() || results.size() != 1 || item.path("trackId").asLong() != appId
                    || version.length() > 48 || !version.matches("[0-9]+([.][0-9]+)*")) {
                throw new RestClientException("Missing or unexpected App Store release");
            }
            var released = Instant.parse(item.path("currentVersionReleaseDate").asText());
            if (released.getEpochSecond() <= 0 || released.getEpochSecond() > 253402300799L) {
                throw new RestClientException("Invalid release date");
            }
            return new Announcement(appId + ":" + version, "iOS 버전 " + version + " 업데이트",
                    "https://apps.apple.com/kr/app/id" + appId, released);
        } catch (IOException | DateTimeParseException ex) {
            throw new RestClientException("Invalid App Store response");
        }
    }
}
