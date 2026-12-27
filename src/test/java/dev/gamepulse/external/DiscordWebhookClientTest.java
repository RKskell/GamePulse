package dev.gamepulse.external;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.gamepulse.external.DiscordWebhookClient.Outcome.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DiscordWebhookClientTest {
    private final HttpClient http = mock(HttpClient.class);
    private final ObjectMapper json = spy(new ObjectMapper());
    private final String token = UUID.randomUUID().toString();
    private final String endpoint = "https://discord.com/api/webhooks/" + 123 + "/" + token;
    private final DiscordWebhookClient client = new DiscordWebhookClient(endpoint, json, http);

    private DiscordWebhookClient.Result send() {
        return client.send("Game", "@everyone 공지", "https://example.org/news");
    }

    @SuppressWarnings("unchecked")
    private void respond(int status, Map<String, List<String>> headers, String body) throws Exception {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.headers()).thenReturn(HttpHeaders.of(headers, (k, v) -> true));
        when(response.body()).thenReturn(body);
        when(http.send(any(), any(HttpResponse.BodyHandler.class))).thenReturn(response);
    }

    @Test
    void sendsOneConfirmedRequestWithLinkAndNoMentions() throws Exception {
        respond(200, Map.of(), "{}");
        assertThat(send().outcome()).isEqualTo(SENT);
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(request.capture(), any());
        assertThat(request.getValue().uri().getQuery()).isEqualTo("wait=true");
        assertThat(request.getValue().method()).isEqualTo("POST");
        assertThat(client.destinationKey()).contains("discord-123");
        var payload = ArgumentCaptor.forClass(Object.class);
        verify(json).writeValueAsBytes(payload.capture());
        var tree = json.valueToTree(payload.getValue());
        assertThat(tree.at("/allowed_mentions/parse").isArray()).isTrue();
        assertThat(tree.at("/allowed_mentions/parse").size()).isZero();
        assertThat(tree.at("/embeds/0/title").asText()).isEqualTo("Game");
        assertThat(tree.at("/embeds/0/description").asText()).isEqualTo("@everyone 공지");
        assertThat(tree.at("/embeds/0/url").asText()).isEqualTo("https://example.org/news");
        assertThat(tree.toString()).doesNotContain(token);
    }

    @Test
    void respectsRateLimitHeaderAndFractionalBody() throws Exception {
        respond(429, Map.of("Retry-After", List.of("80")), "{}");
        assertThat(send()).isEqualTo(new DiscordWebhookClient.Result(RETRY, "HTTP_429", 80));
        respond(429, Map.of(), "{\"retry_after\":35.1}");
        assertThat(send().retryAfterSeconds()).isEqualTo(36);
    }

    @Test
    void onlyRetriesTransientFailuresAndNeverExposesSecrets() throws Exception {
        respond(503, Map.of(), token);
        assertThat(send()).isEqualTo(new DiscordWebhookClient.Result(RETRY, "HTTP_503", 0));
        respond(404, Map.of(), token);
        assertThat(send()).isEqualTo(new DiscordWebhookClient.Result(FAILED, "HTTP_404", 0));
        when(http.send(any(), any())).thenThrow(new HttpTimeoutException(endpoint));
        assertThat(send()).isEqualTo(new DiscordWebhookClient.Result(UNKNOWN, "RESPONSE_UNCONFIRMED", 0));
    }

    @Test
    void rejectsUnexpectedHostsWithoutDisclosingTheToken() {
        assertThatThrownBy(() -> new DiscordWebhookClient(endpoint.replace("discord.com", "example.org"), json, http))
                .isInstanceOf(IllegalArgumentException.class).hasMessageNotContaining(token);
        var disabled = new DiscordWebhookClient("", json, http);
        assertThat(disabled.destinationKey()).isEmpty();
        assertThatThrownBy(disabled::checkConnection).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(http);
    }
}
