package dev.gamepulse.domain;

public enum EventState {
    ONGOING("진행 중"), UPCOMING("예정"), UNCERTAIN("시간 확인 필요"), ENDED("종료"), CANCELLED("취소");

    private final String label;

    EventState(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
