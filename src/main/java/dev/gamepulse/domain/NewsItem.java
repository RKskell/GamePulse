package dev.gamepulse.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;

@Entity
@DynamicUpdate
@Table(name = "news_items")
public class NewsItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id")
    private Game game;
    private String source;
    private String externalId;
    private String title;
    private String sourceUrl;
    private String officialTopics;
    private Instant publishedAt;
    private Instant collectedAt;
    private Instant revisedAt;
    private int revisionCount;
    private String previousTitle;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private SourceCheck sourceCheck;
    private Instant sourceCheckedAt;
    private boolean alertsManaged;

    protected NewsItem() {}

    public String getExternalId() {
        return externalId;
    }

    public void refresh(String nextTitle, String nextUrl, String nextTopics, boolean fromAlerts, Instant detectedAt) {
        // The static local sample must not undo changes from the search feed on every cycle.
        if (alertsManaged && !fromAlerts) return;
        alertsManaged = fromAlerts;
        boolean titleChanged = !title.equals(nextTitle);
        if (!titleChanged && sourceUrl.equals(nextUrl) && sameTopics(nextTopics)) return;

        previousTitle = titleChanged ? title : null;
        if (!sourceUrl.equals(nextUrl)) {
            sourceCheck = null;
            sourceCheckedAt = null;
        }
        title = nextTitle;
        sourceUrl = nextUrl;
        officialTopics = nextTopics;
        revisedAt = detectedAt;
        revisionCount++;
    }

    private boolean sameTopics(String next) {
        if (Objects.equals(officialTopics, next)) return true;
        return officialTopics != null && next != null
                && Set.copyOf(NewsCategory.decode(officialTopics)).equals(Set.copyOf(NewsCategory.decode(next)));
    }
}
