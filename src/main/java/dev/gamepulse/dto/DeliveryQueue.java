package dev.gamepulse.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.gamepulse.domain.KoreanTime;

import java.time.Instant;
import java.util.List;

public record DeliveryQueue(Instant asOf, boolean enabled, boolean remindersEnabled, Instant limitedUntil,
                            List<Group> groups, Scope scope, List<Item> items, int page, boolean hasNext) {
    public enum Scope {
        CURRENT("현재 대상"), PREVIOUS("이전 대상"), DISABLED("자동 발송 꺼짐");

        private final String label;

        Scope(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public record Group(Scope scope, long pending, long retry, long sending, long due, Instant earliestAt) {
        @JsonProperty
        public long scheduled() {
            return pending + retry;
        }
    }

    public record Item(Scope scope, String gameName, String title, DeliveryView.Status status, int attempts,
                       Instant nextAttemptAt, Instant attemptedAt, Instant deadlineAt) {}

    public String seoul(Instant time) {
        return time == null ? "—" : KoreanTime.formatWithSeconds(time);
    }
}
