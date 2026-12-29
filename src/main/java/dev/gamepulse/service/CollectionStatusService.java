package dev.gamepulse.service;

import dev.gamepulse.domain.CollectionSource;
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
import java.util.ArrayList;
import java.util.List;

import static dev.gamepulse.domain.CollectionSource.*;

@Service
public class CollectionStatusService {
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

    public List<CollectionView> list() {
        var latest = results.findAll();
        var rows = new ArrayList<CollectionView>();
        for (GameView game : feed.games()) {
            if (game.steamAppId() != null) {
                rows.add(row(game, STEAM, steam, true, latest.get(new Key(game.id(), STEAM))));
            }
            if (game.appStoreId() != null) {
                rows.add(row(game, APP_STORE_KR, store, true, latest.get(new Key(game.id(), APP_STORE_KR))));
            }
            if (EndfieldFeed.HOME.equals(game.officialNewsUrl())) {
                rows.add(row(game, ENDFIELD_LOCAL, endfield, notices.hasLocal(),
                        latest.get(new Key(game.id(), ENDFIELD_LOCAL))));
                rows.add(row(game, ENDFIELD_ALERTS, endfield, notices.hasRemote(),
                        latest.get(new Key(game.id(), ENDFIELD_ALERTS))));
            }
        }
        return rows;
    }

    private CollectionView row(GameView game, CollectionSource source, Schedule schedule, boolean configured,
                               Result result) {
        State state;
        if (!schedule.enabled()) state = State.DISABLED;
        else if (!configured) state = State.UNCONFIGURED;
        else if (result == null) state = State.WAITING;
        else if (result.failures() > 0) state = State.FAILED;
        else if (result.success().plus(schedule.interval().multipliedBy(2)).isBefore(clock.instant())) state = State.STALE;
        else state = State.SUCCESS;

        if (result == null) result = new Result(null, null, 0, null, false);
        return new CollectionView(game.id(), game.name(), source, state, result.attempt(), result.success(),
                result.failures(), result.added(), result.recoveryPending());
    }
}
