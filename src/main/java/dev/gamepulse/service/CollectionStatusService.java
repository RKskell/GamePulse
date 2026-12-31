package dev.gamepulse.service;

import dev.gamepulse.domain.CollectionSource;
import dev.gamepulse.dto.CollectionIncident;
import dev.gamepulse.dto.CollectionView;
import dev.gamepulse.dto.CollectionView.State;
import dev.gamepulse.dto.GameView;
import dev.gamepulse.external.EndfieldFeed;
import dev.gamepulse.repository.CollectionStatusRepository;
import dev.gamepulse.repository.CollectionStatusRepository.Key;
import dev.gamepulse.repository.CollectionStatusRepository.Result;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static dev.gamepulse.domain.CollectionSource.*;

@Service
public class CollectionStatusService {
    public enum Filter {
        ALL("전체"), ISSUES("실패·지연"), FAILED("실패"), STALE("지연");

        private final String label;

        Filter(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        private boolean matches(CollectionView row) {
            return switch (this) {
                case ALL -> true;
                case ISSUES -> row.state() == State.FAILED || row.state() == State.STALE;
                case FAILED -> row.state() == State.FAILED;
                case STALE -> row.state() == State.STALE;
            };
        }

        public List<CollectionView> select(List<CollectionView> rows) {
            return rows.stream().filter(this::matches).toList();
        }

        public long count(List<CollectionView> rows) {
            return rows.stream().filter(this::matches).count();
        }
    }

    private record Schedule(boolean enabled, Duration interval) {}

    private final FeedService feed;
    private final EndfieldNoticeService notices;
    private final CollectionStatusRepository results;
    private final Clock clock;
    private final Schedule steam;
    private final Schedule store;
    private final Schedule endfield;

    public CollectionStatusService(FeedService feed, EndfieldNoticeService notices, CollectionStatusRepository results,
                                   Clock clock,
                                   @Value("${gamepulse.steam.enabled}") boolean steamEnabled,
                                   @Value("${gamepulse.steam.interval}") Duration steamInterval,
                                   @Value("${gamepulse.app-store.enabled}") boolean storeEnabled,
                                   @Value("${gamepulse.app-store.interval}") Duration storeInterval,
                                   @Value("${gamepulse.endfield.enabled}") boolean endfieldEnabled,
                                   @Value("${gamepulse.endfield.interval}") Duration endfieldInterval) {
        this.feed = feed;
        this.notices = notices;
        this.results = results;
        this.clock = clock;
        this.steam = new Schedule(steamEnabled, steamInterval);
        this.store = new Schedule(storeEnabled, storeInterval);
        this.endfield = new Schedule(endfieldEnabled, endfieldInterval);
    }

    public record History(List<CollectionIncident> items, int page, boolean hasNext) {}

    public History history(Long gameId, CollectionSource source, CollectionIncident.State state, int page, int size) {
        if (gameId != null) feed.game(gameId);
        var items = results.history(gameId, source, state, clock.instant(), size + 1, page * size);
        boolean hasNext = items.size() > size;
        return new History(hasNext ? items.subList(0, size) : items, page, hasNext);
    }

    public List<CollectionView> list() {
        var latest = results.findAll();
        Instant now = clock.instant();
        var rows = new ArrayList<CollectionView>();
        for (GameView game : feed.games()) {
            if (game.steamAppId() != null) {
                rows.add(row(game, STEAM, steam, true, latest.get(new Key(game.id(), STEAM)), now));
            }
            if (game.appStoreId() != null) {
                rows.add(row(game, APP_STORE_KR, store, true, latest.get(new Key(game.id(), APP_STORE_KR)), now));
            }
            if (EndfieldFeed.HOME.equals(game.officialNewsUrl())) {
                rows.add(row(game, ENDFIELD_LOCAL, endfield, notices.hasLocal(),
                        latest.get(new Key(game.id(), ENDFIELD_LOCAL)), now));
                rows.add(row(game, ENDFIELD_ALERTS, endfield, notices.hasRemote(),
                        latest.get(new Key(game.id(), ENDFIELD_ALERTS)), now));
            }
        }
        return rows;
    }

    private CollectionView row(GameView game, CollectionSource source, Schedule schedule, boolean configured,
                               Result result, Instant now) {
        State state;
        if (!schedule.enabled()) state = State.DISABLED;
        else if (!configured) state = State.UNCONFIGURED;
        else if (result == null) state = State.WAITING;
        else if (result.failures() > 0) state = State.FAILED;
        else if (result.success().plus(schedule.interval().multipliedBy(2)).isBefore(now)) state = State.STALE;
        else state = State.SUCCESS;

        if (result == null) result = new Result(null, null, 0, null, false);
        return new CollectionView(game.id(), game.name(), source, state, result.attempt(), result.success(),
                result.failures(), result.added(), result.recoveryPending());
    }
}
