package dev.gamepulse.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.gamepulse.domain.CollectionSource;
import dev.gamepulse.domain.KoreanTime;

import java.time.Instant;

public record CollectionView(long gameId, String gameName, CollectionSource source, State state,
                             Instant lastAttemptAt, Instant lastSuccessAt, int consecutiveFailures, Integer addedCount,
                             boolean recoveryPending) {
    public enum State {
        SUCCESS("성공"), FAILED("실패"), STALE("지연"), WAITING("대기"), DISABLED("꺼짐"), UNCONFIGURED("미설정");

        private final String label;

        State(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    @JsonProperty
    public boolean latestOnly() {
        return source == CollectionSource.APP_STORE_KR;
    }

    public String seoul(Instant time) {
        return time == null ? "—" : KoreanTime.format(time);
    }
}
