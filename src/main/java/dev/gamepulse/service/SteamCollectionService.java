package dev.gamepulse.service;

import dev.gamepulse.domain.SteamRecovery;
import dev.gamepulse.dto.Announcement;
import dev.gamepulse.external.SteamNewsClient;
import dev.gamepulse.repository.GameRepository;
import dev.gamepulse.repository.NewsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class SteamCollectionService {
    private static final Logger log = LoggerFactory.getLogger(SteamCollectionService.class);
    private static final int MAX_EXTRA_PAGES = 4;
    private final SteamNewsClient client;
    private final GameRepository games;
    private final NewsRepository news;
    private final NewsBatchService batches;

    public SteamCollectionService(SteamNewsClient client, GameRepository games, NewsRepository news,
                                  NewsBatchService batches) {
        this.client = client;
        this.games = games;
        this.news = news;
        this.batches = batches;
    }

    public int collect(long gameId, long appId) {
        var game = games.findById(gameId).orElseThrow(GameNotFoundException::new);
        var head = client.fetch(appId);
        if (!game.isSteamInitialized()) {
            return batches.storeSteam(gameId, head);
        }

        var previous = news.lastPublishedAt(gameId, "STEAM");
        long latest = previous == null ? 0 : previous.getEpochSecond();
        var pending = game.steamRecovery();
        // Always poll the head. If another burst overtook it, cover both gaps from the newer boundary.
        if (head.size() >= SteamNewsClient.HEAD_SIZE && oldest(head) >= latest
                && (pending == null || hasNewIds(gameId, head))) {
            pending = new SteamRecovery(pending == null ? latest : pending.since(), oldest(head) + 1);
        }
        if (pending == null) return batches.storeSteam(gameId, head);

        var items = new ArrayList<>(head);
        for (int i = 0; i < MAX_EXTRA_PAGES; i++) {
            var page = client.fetchBefore(appId, pending.before());
            long since = pending.since();
            long before = pending.before();
            for (var item : page) {
                long published = item.publishedAt().getEpochSecond();
                if (published >= since && published < before) items.add(item);
            }
            if (page.size() < SteamNewsClient.PAGE_SIZE || oldest(page) < since) {
                pending = null;
                break;
            }

            // Include the boundary second again so ties are not skipped. The batch deduplicates by gid.
            long next = oldest(page) + 1;
            if (next >= before) break;
            pending = new SteamRecovery(since, next);
        }

        if (pending != null) {
            log.warn("Steam recovery pending appId={} since={} before={}", appId, pending.since(), pending.before());
        }
        // A network failure above leaves the last committed cursor and notification queue untouched.
        return batches.storeSteam(gameId, items, pending);
    }

    private boolean hasNewIds(long gameId, List<Announcement> items) {
        var ids = items.stream().map(Announcement::externalId).distinct().toList();
        return news.existingIds(gameId, "STEAM", ids).size() < ids.size();
    }

    private static long oldest(List<Announcement> items) {
        return items.stream().mapToLong(item -> item.publishedAt().getEpochSecond()).min().orElseThrow();
    }
}
