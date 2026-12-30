package dev.gamepulse.dto;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record DeliveryView(long gameId, String gameName, String title, String sourceUrl,
                           Status status, int attempts, Instant collectedAt, Instant attemptedAt,
                           Instant sentAt, Instant nextAttemptAt, Instant deadlineAt) {
    public enum Status {
        PENDING("발송 대기"), SENDING("발송 중"), SENT("발송 완료"), RETRY("재시도 대기"),
        FAILED("발송 실패"), UNKNOWN("결과 불명"), CANCELLED("취소");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private static final DateTimeFormatter KST = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")
            .withZone(ZoneId.of("Asia/Seoul"));

    public String seoul(Instant instant) {
        return KST.format(instant);
    }
}
