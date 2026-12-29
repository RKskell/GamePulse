package dev.gamepulse.domain;

public enum CollectionSource {
    STEAM("Steam"), APP_STORE_KR("App Store · 한국"),
    ENDFIELD_LOCAL("공식 공지 · 로컬"), ENDFIELD_ALERTS("공식 공지 · 검색 피드");

    private final String label;

    CollectionSource(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
