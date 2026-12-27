package dev.gamepulse.service;

import dev.gamepulse.external.DiscordWebhookClient;
import dev.gamepulse.external.SteamNewsClient.Announcement;
import dev.gamepulse.repository.DeliveryRepository;
import dev.gamepulse.repository.FavoriteRepository;
import dev.gamepulse.repository.GameRepository;
import dev.gamepulse.repository.NewsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;

@Service
public class SteamBatchService {
    private final GameRepository games;
    private final NewsRepository news;
    private final FavoriteRepository favorites;
    private final DeliveryRepository deliveries;
    private final DiscordWebhookClient discord;
    private final Clock clock;

    public SteamBatchService(GameRepository games, NewsRepository news, FavoriteRepository favorites,
                             DeliveryRepository deliveries, DiscordWebhookClient discord, Clock clock) {
        this.games = games;
        this.news = news;
        this.favorites = favorites;
        this.deliveries = deliveries;
        this.discord = discord;
        this.clock = clock;
    }

    @Transactional
    public int store(long gameId, List<Announcement> items) {
        // Serialize batches for this game. HTTP has already completed before taking the lock.
        var game = games.lockById(gameId).orElseThrow(GameNotFoundException::new);
        boolean initialized = game.isSteamInitialized();
        game.markSteamInitialized();
        if (items.isEmpty()) {
            return 0;
        }
        var destination = discord.destinationKey().filter(key -> initialized && favorites.existsById(gameId));
        var ids = items.stream().map(Announcement::gid).toList();
        var seen = new HashSet<>(news.existingSteamIds(gameId, ids));
        int added = 0;
        for (var item : items) {
            if (!seen.add(item.gid())) {
                continue;
            }
            news.insertSteamNews(gameId, item.gid(), item.title(), item.url(), item.publishedAt(), clock.instant());
            destination.ifPresent(key -> deliveries.enqueue(gameId, item.gid(), key, clock.instant()));
            added++;
        }
        return added;
    }
}
