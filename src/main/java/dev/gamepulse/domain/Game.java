package dev.gamepulse.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "games")
public class Game {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private Long steamAppId;
    private Long appStoreId;
    private String officialNewsUrl;
    private boolean steamInitialized;
    private Instant createdAt;
    private Instant updatedAt;

    protected Game() {}

    public Long getId() {
        return id;
    }

    public boolean isSteamInitialized() {
        return steamInitialized;
    }

    public void markSteamInitialized() {
        steamInitialized = true;
    }
}
