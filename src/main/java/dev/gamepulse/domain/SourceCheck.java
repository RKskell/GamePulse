package dev.gamepulse.domain;

/** What the local reader saw when opening the original link. */
public enum SourceCheck {
    VISIBLE("원문 열림"),
    REMOVAL_NOTICE("삭제 안내 표시"),
    NOT_FOUND("페이지 없음"),
    RESTRICTED("접근 제한"),
    UNREACHABLE("연결 실패");

    private final String label;

    SourceCheck(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
