package dev.gamepulse.service;

import dev.gamepulse.dto.Announcement;
import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.domain.NewsItem;
import dev.gamepulse.domain.SteamRecovery;
import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.external.EndfieldFeed;
import dev.gamepulse.repository.DeliveryRepository;
import dev.gamepulse.repository.FavoriteRepository;
import dev.gamepulse.repository.GameRepository;
import dev.gamepulse.repository.NewsRepository;
import dev.gamepulse.repository.OfficialFeedRepository;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class NewsBatchService {
    private static final String APP_STORE = "APP_STORE_KR";
    private final GameRepository games;
    private final NewsRepository news;
    private final OfficialFeedRepository feeds;
    private final FavoriteRepository favorites;
    private final DeliveryRepository deliveries;
    private final DiscordWebhookClient discord;
    private final Clock clock;
    private final Set<NewsCategory> categories;

    public NewsBatchService(GameRepository games, NewsRepository news, FavoriteRepository favorites,
                            DeliveryRepository deliveries, DiscordWebhookClient discord, Clock clock, OfficialFeedRepository feeds,
                            @Value("${gamepulse.discord.categories}") Set<NewsCategory> categories) {
        this.games = games;
        this.news = news;
        this.feeds = feeds;
        this.favorites = favorites;
        this.deliveries = deliveries;
        this.discord = discord;
        this.clock = clock;
        this.categories = categories;
    }

    @Transactional
    public int storeSteam(long gameId, List<Announcement> items) {
        return storeSteam(gameId, items, null);
    }

    @Transactional
    public int storeSteam(long gameId, List<Announcement> items, SteamRecovery remaining) {
        // Serialize batches for this game. HTTP has already completed before taking the lock.
        var game = games.lockById(gameId).orElseThrow(GameNotFoundException::new);
        boolean initialized = game.isSteamInitialized();
        game.recordSteamBatch(remaining);
        return store(gameId, "STEAM", items, initialized, false);
    }

    @Transactional
    public int storeAppStoreRelease(long gameId, Announcement release) {
        games.lockById(gameId).orElseThrow(GameNotFoundException::new);
        // Lookup returns one current release. Ignore stale snapshots and keep Steam's baseline separate.
        var previous = news.lastPublishedAt(gameId, APP_STORE);
        if (previous != null && !release.publishedAt().isAfter(previous)) {
            if (release.publishedAt().equals(previous)) {
                news.existingItems(gameId, APP_STORE, List.of(release.externalId())).forEach(item ->
                        item.refresh(release.title(), release.url(), null, false, clock.instant()));
            }
            return 0;
        }
        return store(gameId, APP_STORE, List.of(release), previous != null, false);
    }

    @Transactional
    public int storeEndfield(String inputKind, List<Announcement> items) {
        var game = games.lockByOfficialNewsUrl(EndfieldFeed.HOME).orElseThrow(GameNotFoundException::new);
        boolean initialized = feeds.recordSuccess(game.getId(), inputKind, clock.instant());
        return store(game.getId(), "ENDFIELD_KR", items, initialized, "ALERTS".equals(inputKind));
    }

    private int store(long gameId, String source, List<Announcement> items, boolean initialized, boolean fromAlerts) {
        if (items.isEmpty()) {
            return 0;
        }
        var destination = discord.destinationKey().filter(key -> initialized && favorites.existsById(gameId));
        var ids = items.stream().map(Announcement::externalId).distinct().toList();
        var existing = news.existingItems(gameId, source, ids).stream()
                .collect(Collectors.toMap(NewsItem::getExternalId, item -> item));
        var seen = new HashSet<String>();
        int added = 0;
        for (var item : items) {
            if (!seen.add(item.externalId())) {
                continue;
            }
            var topics = item.topics().isEmpty() ? List.of(NewsCategory.classify(source, item.title())) : item.topics();
            String codes = item.topics().isEmpty() ? null : topics.stream().map(Enum::name).collect(Collectors.joining(","));
            var stored = existing.get(item.externalId());
            if (stored != null) {
                stored.refresh(item.title(), item.url(), codes, fromAlerts, clock.instant());
                continue;
            }
            news.insertNews(gameId, source, item.externalId(), item.title(), item.url(), item.publishedAt(),
                    clock.instant(), codes, fromAlerts);
            destination.filter(key -> topics.stream().anyMatch(categories::contains))
                    .ifPresent(key -> deliveries.enqueue(gameId, source, item.externalId(), key, clock.instant()));
            added++;
        }
        return added;
    }
}
