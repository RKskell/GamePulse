package dev.gamepulse.external;

import dev.gamepulse.dto.Trailer;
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
    private static final Trailer SEED = new Trailer(6, "게임", "qZijew4BVvs", "출시", "PV", null);
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    @Test
    void keepsKeyOutOfUrlAndAcceptsOnlyOfficialEmbeddableChannelResults() {
        var client = new YouTubeClient(builder, "test-marker");
        server.expect(requestTo(containsString("/videos?part=snippet&id=qZijew4BVvs")))
                .andExpect(header("X-Goog-Api-Key", "test-marker"))
                .andExpect(requestTo(not(containsString("test-marker"))))
                .andRespond(withSuccess("""
                        {"items":[{"id":"qZijew4BVvs","snippet":{"channelId":"UCIf9gYpmmIJV7flBhUhuqYQ"}}]}
                        """, MediaType.APPLICATION_JSON));
        String entry = """
                {"id":{"videoId":"abcd1234_X-"},"snippet":{"channelId":"UCIf9gYpmmIJV7flBhUhuqYQ",
                "liveBroadcastContent":"none","title":"A &amp; B","publishedAt":"2026-12-15T00:00:00Z"}}
                """;
        server.expect(requestTo(containsString("/search?")))
                .andExpect(queryParam("videoEmbeddable", "true"))
                .andExpect(queryParam("channelId", "UCIf9gYpmmIJV7flBhUhuqYQ"))
                .andExpect(requestTo(not(containsString("test-marker"))))
                .andRespond(withSuccess("{\"items\":[" + String.join(",", entry, entry.replace("UCIf", "UCXX"),
                        entry.replace("abcd1234_X-", "bad/path"), entry.replace("none", "live"),
                        entry.replace("2026-", "bad-")) + "]}", MediaType.APPLICATION_JSON));
        assertThat(client.recent(SEED)).extracting(Trailer::title).containsExactly("A & B");
        server.verify();
    }

    @Test
    void noKeySkipsRemoteCallsAndUnavailableChannelStopsSearch() {
        assertThat(new YouTubeClient(builder, "").recent(SEED)).isEmpty();
        server.expect(anything()).andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> new YouTubeClient(builder, "test-marker").recent(SEED))
                .isInstanceOf(RestClientException.class);
        server.verify();
    }
}
