package dev.gamepulse.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.gamepulse.domain.CollectionSource;
import dev.gamepulse.domain.KoreanTime;

import java.time.Instant;

public record CollectionIncident(long gameId, String gameName, CollectionSource source,
                                 Instant firstFailedAt, Instant lastFailedAt, int failureCount,
                                 Instant recoveredAt) {
    public enum State { OPEN, RECOVERED }

    @JsonProperty
    public State state() {
        return recoveredAt == null ? State.OPEN : State.RECOVERED;
    }

    public String seoul(Instant time) {
        return time == null ? "—" : KoreanTime.format(time);
    }
}
