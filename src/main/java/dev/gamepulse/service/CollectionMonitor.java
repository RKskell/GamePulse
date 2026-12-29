package dev.gamepulse.service;

import dev.gamepulse.domain.CollectionSource;
import dev.gamepulse.repository.CollectionStatusRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Clock;

@Service
public class CollectionMonitor {
    private static final Logger log = LoggerFactory.getLogger(CollectionMonitor.class);
    private final CollectionStatusRepository results;
    private final Clock clock;

    public CollectionMonitor(CollectionStatusRepository results, Clock clock) {
        this.results = results;
        this.clock = clock;
    }

    @FunctionalInterface
    public interface Collection {
        int run() throws IOException;
    }

    // Called outside the news transaction. A failed write must not erase the last successful run.
    public int run(long gameId, CollectionSource source, Collection job) {
        var started = clock.instant();
        int added;
        try {
            added = job.run();
        } catch (IOException | RuntimeException ex) {
            log.warn("Collection failed game={} source={} ({})", gameId, source, ex.getClass().getSimpleName());
            added = -1;
        }

        try {
            if (added < 0) results.failure(gameId, source, started);
            else results.success(gameId, source, started, clock.instant(), added);
        } catch (DataAccessException ex) {
            log.warn("Cannot record collection status game={} source={} ({})", gameId, source, ex.getClass().getSimpleName());
        }
        return added;
    }
}
