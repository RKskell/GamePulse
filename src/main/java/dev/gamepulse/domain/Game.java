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
    private Instant createdAt;
    private Instant updatedAt;

    protected Game() {}
}
