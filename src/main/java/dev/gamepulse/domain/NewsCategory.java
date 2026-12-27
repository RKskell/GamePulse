package dev.gamepulse.domain;

import java.util.regex.Pattern;

public enum NewsCategory {
    MAINTENANCE("점검"), EVENT("이벤트"), UPDATE("업데이트"), NEWS("소식");

    private static final Pattern DOWNTIME = Pattern.compile("점검|maintenance|downtime", Pattern.CASE_INSENSITIVE);
    private static final Pattern EVENTS = Pattern.compile("이벤트|행사|축제|\\b(events?|festival|tournament)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PATCH = Pattern.compile("업데이트|패치|핫픽스|\\b(updates?|patch(es)?|hotfix)\\b", Pattern.CASE_INSENSITIVE);
    private final String label;

    NewsCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static NewsCategory classify(String source, String title) {
        if ("APP_STORE_KR".equals(source)) return UPDATE;
        if (DOWNTIME.matcher(title).find()) return MAINTENANCE;
        if (EVENTS.matcher(title).find()) return EVENT;
        if (PATCH.matcher(title).find()) return UPDATE;
        return NEWS;
    }
}
