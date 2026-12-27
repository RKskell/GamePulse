package dev.gamepulse.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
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

    protected NewsItem() {}
}
