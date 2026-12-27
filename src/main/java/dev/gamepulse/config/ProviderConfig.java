package dev.gamepulse.config;

import dev.gamepulse.external.YouTubeClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class ProviderConfig {
    @Bean
    RestClient steamRestClient(RestClient.Builder builder) {
        return builder.baseUrl("https://api.steampowered.com").requestFactory(requestFactory()).build();
    }

    @Bean
    YouTubeClient youtubeClient(RestClient.Builder builder, @Value("${gamepulse.youtube.api-key:}") String key) {
        return new YouTubeClient(builder.requestFactory(requestFactory()), key);
    }

    private JdkClientHttpRequestFactory requestFactory() {
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        var factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(8));
        return factory;
    }
}
