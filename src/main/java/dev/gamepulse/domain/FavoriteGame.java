package dev.gamepulse.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "favorite_games")
public class FavoriteGame {
    @Id
    private Long gameId;

    protected FavoriteGame() {}
}
