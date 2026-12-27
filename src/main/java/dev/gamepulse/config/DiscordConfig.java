package dev.gamepulse.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.gamepulse.external.DiscordWebhookClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class DiscordConfig {
    @Bean
    DiscordWebhookClient discordWebhookClient(@Value("${gamepulse.discord.enabled}") boolean enabled,
                                               @Value("${gamepulse.discord.webhook-url}") String url,
                                               ObjectMapper json) {
        if (enabled && url.isBlank()) {
            throw new IllegalArgumentException("DISCORD_ENABLED requires DISCORD_WEBHOOK_URL");
        }
        return DiscordWebhookClient.create(enabled ? url : "", json);
    }

    @Bean
    Clock utcClock() {
        return Clock.systemUTC();
    }
}
