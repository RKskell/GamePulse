package dev.gamepulse.external;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Opt-in manual check. Never use an argument for a webhook secret. */
public final class DiscordConnectionCheck {
    public static void main(String[] args) throws IOException {
        var config = new Properties();
        if (Files.exists(Path.of(".env"))) {
            try (var reader = Files.newBufferedReader(Path.of(".env"))) {
                config.load(reader);
            }
        }
        String url = System.getenv().getOrDefault("DISCORD_WEBHOOK_URL", config.getProperty("DISCORD_WEBHOOK_URL", ""));
        var client = DiscordWebhookClient.create(url, new ObjectMapper());
        DiscordWebhookClient.Result result;
        try {
            result = client.checkConnection();
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Check DISCORD_WEBHOOK_URL and connectivity");
        }
        if (result.outcome() != DiscordWebhookClient.Outcome.SENT) {
            throw new IllegalStateException("Discord check: " + result.errorCode());
        }
        System.out.println("Discord confirmed the connection check.");
    }
}
