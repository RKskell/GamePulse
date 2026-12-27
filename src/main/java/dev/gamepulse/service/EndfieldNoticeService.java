package dev.gamepulse.service;

import dev.gamepulse.external.EndfieldFeedClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
public class EndfieldNoticeService {
    private static final Logger log = LoggerFactory.getLogger(EndfieldNoticeService.class);
    private static final Path FILE = Path.of(".local", "endfield-notices.xml");
    private final NewsBatchService batches;
    private final EndfieldFeedClient client;
    private final String feedUrl;
    private final boolean enabled;
    private volatile String lastResult;

    public EndfieldNoticeService(NewsBatchService batches, EndfieldFeedClient client,
                                 @Value("${gamepulse.endfield.feed-url:}") String feedUrl,
                                 @Value("${gamepulse.endfield.enabled:false}") boolean enabled) {
        this.batches = batches;
        this.client = client;
        this.feedUrl = feedUrl.strip();
        this.enabled = enabled;
    }

    public String status() {
        if (!enabled) return "공식 공지 수집이 꺼져 있습니다.";
        if (lastResult == null) return "공식 공지 입력을 기다리고 있습니다.";
        return lastResult;
    }

    public void collect() {
        boolean local = Files.isRegularFile(FILE);
        boolean localOk = !local || sync("LOCAL");
        if (!feedUrl.isEmpty()) {
            boolean remoteOk = sync("ALERTS");
            lastResult = !remoteOk ? "검색 피드 조회 실패 · 저장된 공지를 표시합니다."
                    : !localOk ? "로컬 자료 읽기 실패 · 검색 피드만 확인했습니다."
                    : "검색 피드 확인 완료 · 색인 지연으로 일부 공지가 늦게 표시될 수 있습니다.";
        } else {
            lastResult = !localOk ? "로컬 공지 자료를 읽지 못했습니다."
                    : local ? "로컬 공지 자료만 사용 중 · 새 글 검색 피드 미설정"
                    : "공식 공지 입력 미설정 · 원문은 공식 사이트에서 확인하세요.";
        }
    }

    private boolean sync(String input) {
        try {
            var items = "LOCAL".equals(input) ? client.local(FILE) : client.remote(feedUrl);
            int added = batches.storeEndfield(input, items);
            log.info("Endfield notices input={} received={} added={}", input, items.size(), added);
            return true;
        } catch (IOException | RuntimeException ex) {
            log.warn("Endfield notices failed input={} ({})", input, ex.getClass().getSimpleName());
            return false;
        }
    }
}
