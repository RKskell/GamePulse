package dev.gamepulse.external;

import com.fasterxml.jackson.databind.JsonNode;
import dev.gamepulse.dto.Trailer;
import dev.gamepulse.dto.YouTubeChannel;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.HtmlUtils;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

public class YouTubeClient {
    private final RestClient http;
    private final boolean configured;

    public YouTubeClient(RestClient.Builder builder, String key) {
        configured = !key.isBlank();
        this.http = builder.baseUrl("https://www.googleapis.com/youtube/v3")
                .defaultHeader("X-Goog-Api-Key", key.strip()).build();
    }

    public boolean configured() {
        return configured;
    }

    public List<Trailer> recent(YouTubeChannel source) {
        if (!configured) return List.of();
        if (!source.valid()) throw new RestClientException("Invalid YouTube channel");
        String channel = source.channelId();
        var results = items("/search?part=snippet&type=video&channelId={id}&order=date&maxResults=12"
                + "&regionCode=KR&videoEmbeddable=true&videoSyndicated=true&q={query}", channel,
                "PV|트레일러|쇼케이스|전투 시연|캐릭터 플레이|Trailer");
        var trailers = new ArrayList<Trailer>();
        for (var item : results) {
            var snippet = item.path("snippet");
            var id = item.path("id").path("videoId").asText();
            String title = HtmlUtils.htmlUnescape(snippet.path("title").asText("")).strip();
            if (!channel.equals(snippet.path("channelId").asText()) || !id.matches("[A-Za-z0-9_-]{11}")
                    || title.isEmpty() || title.length() > 300
                    || !"none".equals(snippet.path("liveBroadcastContent").asText())) continue;
            try {
                trailers.add(new Trailer(source.gameId(), source.gameName(), id, title, "공식 영상",
                        Instant.parse(snippet.path("publishedAt").asText())));
            } catch (DateTimeParseException ignored) {
                // A malformed entry should not hide other videos.
            }
        }
        return trailers;
    }

    private JsonNode items(String path, Object... variables) {
        var response = http.get().uri(path, variables).retrieve().body(JsonNode.class);
        if (response == null || !response.path("items").isArray()) {
            throw new RestClientException("Invalid YouTube response");
        }
        return response.path("items");
    }
}
