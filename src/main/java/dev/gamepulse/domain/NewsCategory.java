package dev.gamepulse.domain;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public enum NewsCategory {
    MAINTENANCE("점검"), CHARACTER("신규 캐릭터"), EVENT("이벤트"), UPDATE("업데이트"), NEWS("소식");

    private static final Pattern DOWNTIME = Pattern.compile("점검|maintenance|downtime", Pattern.CASE_INSENSITIVE);
    private static final Pattern REVEAL = Pattern.compile(
            "(신규|새로운|신규 출시)\\s*(?:[1-6]성\\s*)?(오퍼레이터|캐릭터)"
            + "|(오퍼레이터|캐릭터)\\s*(?:[「『【\\[][^」』】\\]]{1,40}[」』】\\]]\\s*)?(정보\\s*공개|공개|소개|첫 공개|등장|쇼케이스|전투 시연)"
            + "|new (operator|character)|operator showcase", Pattern.CASE_INSENSITIVE);
    private static final Pattern EVENTS = Pattern.compile("이벤트|행사|축제|\\b(events?|festival|tournament)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PATCH = Pattern.compile("업데이트|패치|핫픽스|\\b(updates?|patch(es)?|hotfix)\\b", Pattern.CASE_INSENSITIVE);
    private final String label;

    NewsCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static List<NewsCategory> official(String text, List<String> tags) {
        var topics = new LinkedHashSet<NewsCategory>();
        if (DOWNTIME.matcher(text).find()) topics.add(MAINTENANCE);
        if (REVEAL.matcher(text).find()) topics.add(CHARACTER);
        if (EVENTS.matcher(text).find() || text.contains("출석 체크")) topics.add(EVENT);
        if (PATCH.matcher(text).find()) topics.add(UPDATE);
        for (var tag : tags) {
            for (var topic : values()) {
                if (topic.name().equalsIgnoreCase(tag) || topic.label.equals(tag)) topics.add(topic);
            }
        }
        if (topics.size() > 1) topics.remove(NEWS);
        return topics.isEmpty() ? List.of(NEWS) : List.copyOf(topics);
    }

    public static List<NewsCategory> decode(String codes) {
        return Arrays.stream(codes.split(",")).map(NewsCategory::valueOf).toList();
    }

    public static String notificationTitle(String codes, String title) {
        if (codes == null) return title;
        return decode(codes).stream().map(NewsCategory::label).collect(Collectors.joining(" · ", "[", "] ")) + title;
    }

    public static NewsCategory classify(String source, String title) {
        if ("APP_STORE_KR".equals(source)) return UPDATE;
        if (DOWNTIME.matcher(title).find()) return MAINTENANCE;
        if (EVENTS.matcher(title).find()) return EVENT;
        if (PATCH.matcher(title).find()) return UPDATE;
        return NEWS;
    }
}
