package dev.gamepulse.service;

import dev.gamepulse.domain.CollectionSource;
import dev.gamepulse.external.EndfieldFeed;
import dev.gamepulse.external.EndfieldFeedClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;

@Service
public class EndfieldNoticeService {
    private static final Logger log = LoggerFactory.getLogger(EndfieldNoticeService.class);
    private static final Path FILE = Path.of(".local", "endfield-notices.xml");
    private final NewsBatchService batches;
    private final EndfieldFeedClient client;
    private final CollectionMonitor monitor;
    private final FeedService feed;
    private final String feedUrl;
    private final boolean enabled;
    private volatile String lastResult;

    public EndfieldNoticeService(NewsBatchService batches, EndfieldFeedClient client,
                                 CollectionMonitor monitor, FeedService feed,
                                 @Value("${gamepulse.endfield.feed-url:}") String feedUrl,
                                 @Value("${gamepulse.endfield.enabled:false}") boolean enabled) {
        this.batches = batches;
        this.client = client;
        this.monitor = monitor;
        this.feed = feed;
        this.feedUrl = feedUrl.strip();
        this.enabled = enabled;
    }

    public String status() {
        if (!enabled) return "공식 공지 수집이 꺼져 있습니다.";
        if (lastResult == null) return "공식 공지 입력을 기다리고 있습니다.";
        return lastResult;
    }

    public boolean hasLocal() {
        return Files.isRegularFile(FILE);
    }

    public boolean hasRemote() {
        return !feedUrl.isEmpty();
    }

    public void collect() {
        var game = feed.games().stream().filter(g -> EndfieldFeed.HOME.equals(g.officialNewsUrl()))
                .findFirst().orElseThrow(GameNotFoundException::new);
        boolean local = hasLocal();
        boolean localOk = !local || sync(game.id(), CollectionSource.ENDFIELD_LOCAL);
        if (hasRemote()) {
            boolean remoteOk = sync(game.id(), CollectionSource.ENDFIELD_ALERTS);
            lastResult = !remoteOk ? "검색 피드 조회 실패 · 저장된 공지를 표시합니다."
                    : !localOk ? "로컬 자료 읽기 실패 · 검색 피드만 확인했습니다."
                    : "검색 피드 확인 완료 · 색인 지연으로 일부 공지가 늦게 표시될 수 있습니다.";
        } else {
            lastResult = !localOk ? "로컬 공지 자료를 읽지 못했습니다."
                    : local ? "로컬 공지 자료만 사용 중 · 새 글 검색 피드 미설정"
                    : "공식 공지 입력 미설정 · 원문은 공식 사이트에서 확인하세요.";
        }
    }

    private boolean sync(long gameId, CollectionSource source) {
        return monitor.run(gameId, source, () -> {
            boolean local = source == CollectionSource.ENDFIELD_LOCAL;
            String input = local ? "LOCAL" : "ALERTS";
            var items = local ? client.local(FILE) : client.remote(feedUrl);
            int added = batches.storeEndfield(input, items);
            log.info("Endfield notices input={} received={} added={}", input, items.size(), added);
            return added;
        }) >= 0;
    }
}
