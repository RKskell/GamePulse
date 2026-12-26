package dev.gamepulse.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
public class WebConfig implements WebMvcConfigurer {
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // Reject cross-origin browser writes to the local user's favorites, including form posts.
        registry.addMapping("/games/*/favorite").allowedOrigins();
        registry.addMapping("/api/favorites/*").allowedOrigins();
    }
}
