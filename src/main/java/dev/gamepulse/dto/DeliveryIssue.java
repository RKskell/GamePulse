package dev.gamepulse.dto;

import dev.gamepulse.dto.DeliveryView.Status;

/** Only fixed messages may cross the history API boundary, including for legacy rows. */
public record DeliveryIssue(String reason, String action) {
    public static DeliveryIssue from(Status status, String error) {
        return switch (status) {
            case UNKNOWN -> new DeliveryIssue(switch (error) {
                case "INTERRUPTED", "WORKER_INTERRUPTED" -> "발송 처리 중단";
                case "CLIENT_ERROR" -> "발송 처리 오류";
                case "RESPONSE_UNCONFIRMED" -> "Discord 응답 미확인";
                case null, default -> "수신 여부 미확인";
            }, "Discord 채널에서 직접 확인하세요. 중복을 막기 위해 자동으로 다시 보내지 않습니다.");
            case RETRY, FAILED -> failure(status, error);
            case PENDING, SENDING, SENT, CANCELLED -> null;
        };
    }

    private static DeliveryIssue failure(Status status, String error) {
        var issue = switch (error) {
            case "HTTP_429" -> new DeliveryIssue("Discord 요청 제한", "요청 제한이 풀린 뒤 새 알림의 발송 결과를 확인하세요.");
            case "CONNECT_FAILED" -> new DeliveryIssue("Discord 연결 실패",
                    "앱을 실행하는 PC의 인터넷 연결과 Discord 접속 상태를 확인하세요.");
            case "HTTP_401", "HTTP_404" -> new DeliveryIssue(
                    error.equals("HTTP_401") ? "웹훅 인증 실패" : "웹훅을 찾을 수 없음",
                    "채널에 웹훅이 남아 있는지 확인하고 앱에 설정한 웹훅 주소와 비교하세요.");
            case "HTTP_403" -> new DeliveryIssue("웹훅 접근 거부", "Discord에서 대상 채널의 웹훅 사용 권한을 확인하세요.");
            case "HTTP_400", "INVALID_PAYLOAD" -> new DeliveryIssue(
                    error.equals("HTTP_400") ? "Discord 요청 형식 오류" : "메시지 생성 실패",
                    "공지 제목의 길이와 원문 링크 형식을 확인하세요.");
            case String code when code.matches("HTTP_5[0-9]{2}") -> new DeliveryIssue("Discord 서버 오류",
                    "Discord 서비스 상태와 이후 알림의 발송 결과를 확인하세요.");
            case null, default -> new DeliveryIssue("원인 미확인", "알림 설정과 같은 시각의 다른 발송 결과를 확인하세요.");
        };
        return status == Status.RETRY
                ? new DeliveryIssue(issue.reason(), "다음 시도 예정 시각이 지나도 발송되지 않으면 대기열 진단을 확인하세요.")
                : issue;
    }
}
