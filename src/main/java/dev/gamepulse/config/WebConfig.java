package dev.gamepulse.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
public class WebConfig implements WebMvcConfigurer {
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // Reject cross-origin browser writes to local settings, including form posts.
        registry.addMapping("/settings/notifications/*").allowedOrigins();
        registry.addMapping("/games/*/favorite").allowedOrigins();
        registry.addMapping("/api/favorites/*").allowedOrigins();
        registry.addMapping("/api/news/*/source-check").allowedOrigins().allowedMethods("POST", "DELETE");
        registry.addMapping("/events/**").allowedOrigins().allowedMethods("GET", "POST");
    }
}
