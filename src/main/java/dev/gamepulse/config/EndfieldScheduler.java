package dev.gamepulse.config;

import dev.gamepulse.service.EndfieldNoticeService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "gamepulse.endfield.enabled", havingValue = "true")
public class EndfieldScheduler {
    private final EndfieldNoticeService notices;

    public EndfieldScheduler(EndfieldNoticeService notices) {
        this.notices = notices;
    }

    @Scheduled(fixedDelayString = "${gamepulse.endfield.interval}")
    public void collect() {
        notices.collect();
    }
}
