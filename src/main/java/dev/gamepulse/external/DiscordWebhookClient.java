package dev.gamepulse.external;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

public class DiscordWebhookClient {
    private static final Pattern WEBHOOK = Pattern.compile(
            "https://discord[.]com/api/(?:v10/)?webhooks/([0-9]{1,20})/[a-zA-Z0-9._-]+/?");
    private final HttpClient http;
    private final ObjectMapper json;
    private final URI endpoint;
    private final String destination;

    public DiscordWebhookClient(String url, ObjectMapper json, HttpClient http) {
        this.json = json;
        this.http = http;
        var match = WEBHOOK.matcher(url.strip());
        if (!url.isBlank() && !match.matches()) {
            throw new IllegalArgumentException("Invalid DISCORD_WEBHOOK_URL: use the Discord HTTPS webhook URL");
        }
        destination = url.isBlank() ? null : "discord-" + match.group(1);
        endpoint = url.isBlank() ? null : URI.create(url.strip().replaceFirst("/$", "") + "?wait=true");
    }

    public static DiscordWebhookClient create(String url, ObjectMapper json) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        return new DiscordWebhookClient(url, json, http);
    }

    public Optional<String> destinationKey() {
        return Optional.ofNullable(destination);
    }

    public Result send(String game, String title, String link) {
        var embed = Map.of("title", game, "description", title, "url", link, "color", 0x71e6be);
        return post(Map.of("embeds", List.of(embed), "allowed_mentions", Map.of("parse", List.of())));
    }

    public Result checkConnection() {
        return post(Map.of("content", "GamePulse • Discord 웹훅 연결 확인 메시지입니다.",
                "allowed_mentions", Map.of("parse", List.of())));
    }

    private Result post(Map<String, ?> payload) {
        if (endpoint == null) {
            throw new IllegalStateException("DISCORD_WEBHOOK_URL is missing");
        }
        try {
            var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload))).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 200 || status == 204) {
                return new Result(Outcome.SENT, null, 0);
            }
            if (status == 429) {
                return new Result(Outcome.RETRY, "HTTP_429", retryAfter(response));
            }
            return new Result(status >= 500 ? Outcome.RETRY : Outcome.FAILED, "HTTP_" + status, 0);
        } catch (JsonProcessingException ex) {
            return new Result(Outcome.FAILED, "INVALID_PAYLOAD", 0);
        } catch (HttpConnectTimeoutException | ConnectException ex) {
            return new Result(Outcome.RETRY, "CONNECT_FAILED", 0);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new Result(Outcome.UNKNOWN, "INTERRUPTED", 0);
        } catch (IOException ex) {
            // A request may already have reached Discord. Never persist the exception or URI.
            return new Result(Outcome.UNKNOWN, "RESPONSE_UNCONFIRMED", 0);
        }
    }

    private long retryAfter(HttpResponse<String> response) {
        var header = response.headers().firstValue("Retry-After");
        try {
            double seconds = header.isPresent() ? Double.parseDouble(header.get())
                    : json.readTree(response.body()).path("retry_after").asDouble(60);
            if (Double.isFinite(seconds) && seconds > 0 && seconds < Integer.MAX_VALUE) {
                return (long) Math.ceil(seconds);
            }
        } catch (JsonProcessingException | NumberFormatException ignored) {
            // Fall back to a conservative delay on malformed rate-limit responses.
        }
        return 60;
    }

    public enum Outcome { SENT, RETRY, FAILED, UNKNOWN }
    public record Result(Outcome outcome, String errorCode, long retryAfterSeconds) {}
}
