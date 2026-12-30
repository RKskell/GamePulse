package dev.gamepulse.service;

import dev.gamepulse.dto.GameView;
import dev.gamepulse.dto.Trailer;
import dev.gamepulse.dto.YouTubeChannel;
import dev.gamepulse.external.YouTubeClient;
import dev.gamepulse.repository.TrailerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class TrailerService {
    private static final Logger log = LoggerFactory.getLogger(TrailerService.class);
    private final TrailerRepository trailers;
    private final FeedService feed;
    private final FavoriteService favorites;
    private final YouTubeClient youtube;
    private final Clock clock;
    private record Snapshot(Instant expires, List<Trailer> results) {}
    private final Map<Long, Snapshot> recent = new ConcurrentHashMap<>();

    public TrailerService(TrailerRepository trailers, FeedService feed, FavoriteService favorites,
                          YouTubeClient youtube, Clock clock) {
        this.trailers = trailers;
        this.feed = feed;
        this.favorites = favorites;
        this.youtube = youtube;
        this.clock = clock;
    }

    public Map<Long, String> channelIds() {
        return trailers.channels().stream().filter(YouTubeChannel::valid)
                .collect(Collectors.toMap(YouTubeChannel::gameId, YouTubeChannel::channelId));
    }

    public void refresh() {
        if (!youtube.configured()) return;
        for (var channel : trailers.channels()) {
            try {
                var list = youtube.recent(channel);
                recent.put(channel.gameId(), new Snapshot(clock.instant().plus(Duration.ofDays(1)), List.copyOf(list)));
                log.info("YouTube game={} results={}", channel.gameId(), list.size());
            } catch (RestClientException ex) {
                log.warn("YouTube unavailable game={} ({})", channel.gameId(), ex.getClass().getSimpleName());
            }
        }
    }

    public List<Trailer> search(Long gameId, String q, boolean favoritesOnly) {
        if (gameId != null) feed.game(gameId);
        String term = q.strip().toLowerCase(Locale.ROOT);
        var saved = favoritesOnly ? favorites.games().stream().map(GameView::id).collect(Collectors.toSet()) : Set.of();
        var results = new LinkedHashMap<String, Trailer>();
        var now = clock.instant();
        recent.values().removeIf(snapshot -> !now.isBefore(snapshot.expires()));
        recent.values().stream().flatMap(s -> s.results().stream())
                .sorted(Comparator.comparing(Trailer::publishedAt).reversed().thenComparing(Trailer::videoId))
                .forEach(t -> results.putIfAbsent(t.videoId(), t));
        trailers.curated().forEach(t -> results.putIfAbsent(t.videoId(), t));
        return results.values().stream()
                .filter(t -> gameId == null || t.gameId() == gameId)
                .filter(t -> !favoritesOnly || saved.contains(t.gameId()))
                .filter(t -> (t.gameName() + " " + t.title() + " " + t.category()).toLowerCase(Locale.ROOT).contains(term))
                .toList();
    }
}
