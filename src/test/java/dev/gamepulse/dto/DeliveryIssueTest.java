package dev.gamepulse.dto;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static dev.gamepulse.dto.DeliveryView.Status.*;
import static org.assertj.core.api.Assertions.assertThat;

class DeliveryIssueTest {
    @ParameterizedTest
    @CsvSource({
            "HTTP_400, 요청 형식, 원문 링크",
            "HTTP_401, 인증 실패, 웹훅 주소",
            "HTTP_403, 접근 거부, 권한",
            "HTTP_404, 찾을 수 없음, 웹훅 주소",
            "HTTP_429, 요청 제한, 새 알림",
            "HTTP_500, 서버 오류, 서비스 상태",
            "HTTP_599, 서버 오류, 서비스 상태",
            "CONNECT_FAILED, 연결 실패, 인터넷 연결",
            "INVALID_PAYLOAD, 메시지 생성 실패, 원문 링크"
    })
    void finalFailureSuggestsChecksWithoutPromisingAnotherAttempt(String code, String reason, String action) {
        var issue = DeliveryIssue.from(FAILED, code);
        assertThat(issue.reason()).contains(reason);
        assertThat(issue.action()).contains(action).doesNotContain("다음 시도 예정");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "HTTP_503 private", "HTTP_404_extra", "HTTP_600", "internal message"})
    void unrecognizedValuesNeverBecomePublicText(String code) {
        assertThat(DeliveryIssue.from(FAILED, code).reason()).isEqualTo("원인 미확인");
        assertThat(DeliveryIssue.from(RETRY, code).reason()).isEqualTo("원인 미확인");
        assertThat(DeliveryIssue.from(UNKNOWN, code).reason()).isEqualTo("수신 여부 미확인");
    }

    @Test
    void aPreviousFailureDoesNotDescribeOtherStates() {
        for (var status : java.util.List.of(PENDING, SENDING, SENT, CANCELLED)) {
            assertThat(DeliveryIssue.from(status, "HTTP_503")).isNull();
        }
        assertThat(DeliveryIssue.from(UNKNOWN, "WORKER_INTERRUPTED").reason()).isEqualTo("발송 처리 중단");
        assertThat(DeliveryIssue.from(UNKNOWN, "CLIENT_ERROR").action()).contains("채널에서 직접 확인");
    }
}
