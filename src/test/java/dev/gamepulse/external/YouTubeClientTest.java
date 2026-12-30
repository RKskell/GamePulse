package dev.gamepulse.external;

import dev.gamepulse.dto.Trailer;
import dev.gamepulse.dto.YouTubeChannel;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class YouTubeClientTest {
    private static final YouTubeChannel CHANNEL = new YouTubeChannel(6, "게임", "UCIf9gYpmmIJV7flBhUhuqYQ");
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    @Test
    void keepsKeyOutOfUrlAndAcceptsOnlyOfficialEmbeddableChannelResults() {
        var client = new YouTubeClient(builder, "test-marker");
        String entry = """
                {"id":{"videoId":"abcd1234_X-"},"snippet":{"channelId":"UCIf9gYpmmIJV7flBhUhuqYQ",
                "liveBroadcastContent":"none","title":"A &amp; B","publishedAt":"2026-12-15T00:00:00Z"}}
                """;
        server.expect(requestTo(containsString("/search?")))
                .andExpect(header("X-Goog-Api-Key", "test-marker"))
                .andExpect(queryParam("regionCode", "KR"))
                .andExpect(queryParam("videoSyndicated", "true"))
                .andExpect(queryParam("videoEmbeddable", "true"))
                .andExpect(queryParam("channelId", "UCIf9gYpmmIJV7flBhUhuqYQ"))
                .andExpect(requestTo(not(containsString("test-marker"))))
                .andRespond(withSuccess("{\"items\":[" + String.join(",", entry, entry.replace("UCIf", "UCXX"),
                        entry.replace("abcd1234_X-", "bad/path"), entry.replace("none", "live"),
                        entry.replace("2026-", "bad-")) + "]}", MediaType.APPLICATION_JSON));
        assertThat(client.recent(CHANNEL)).extracting(Trailer::title).containsExactly("A & B");
        server.verify();
    }

    @Test
    void missingKeyAndInvalidChannelNeverSendRequests() {
        assertThat(new YouTubeClient(builder, "").recent(CHANNEL)).isEmpty();
        assertThatThrownBy(() -> new YouTubeClient(builder, "test-marker")
                .recent(new YouTubeChannel(6, "게임", "UCbad/path")))
                .isInstanceOf(RestClientException.class);
        server.verify();
    }
}
