package dev.gamepulse.service;

import dev.gamepulse.dto.AppStoreVersion;
import dev.gamepulse.dto.GameView;
import dev.gamepulse.repository.AppStoreHistoryRepository;
import dev.gamepulse.repository.NewsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class AppStoreHistoryService {
    public record History(long gameId, String storeUrl, int observedCount, int referenceOnlyCount,
                          List<AppStoreVersion> versions) {}

    private final AppStoreHistoryRepository repository;
    private final NewsRepository news;

    public AppStoreHistoryService(AppStoreHistoryRepository repository, NewsRepository news) {
        this.repository = repository;
        this.news = news;
    }

    public History history(GameView game) {
        Long appId = game.appStoreId();
        if (appId == null) return new History(game.id(), null, 0, 0, List.of());

        // Calendar-only references never enter the news or delivery pipeline.
        var versions = new HashMap<String, AppStoreVersion>();
        String prefix = appId + ":";
        for (var row : news.appStoreReleases(game.id())) {
            if (!row.getExternalId().startsWith(prefix)) continue;
            var version = row.getExternalId().substring(prefix.length());
            versions.put(version, new AppStoreVersion(version, AppStoreVersion.Origin.LOOKUP, null,
                    row.getPublishedAt(), row.getCollectedAt()));
        }
        int observed = versions.size();
        for (var row : repository.references(appId)) versions.putIfAbsent(row.version(), row);
        var ordered = versions.values().stream().sorted(Comparator
                .comparing(AppStoreHistoryService::date).reversed()
                .thenComparing(AppStoreVersion::publishedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(AppStoreVersion::version)).toList();
        return new History(game.id(), "https://apps.apple.com/kr/app/id" + appId,
                observed, ordered.size() - observed, ordered);
    }

    private static LocalDate date(AppStoreVersion row) {
        return row.storeDate() != null ? row.storeDate() : row.publishedAt().atZone(ZoneOffset.UTC).toLocalDate();
    }
}
