package dev.gamepulse.service;

import dev.gamepulse.dto.GameView;
import dev.gamepulse.repository.DeliveryRepository;
import dev.gamepulse.repository.FavoriteRepository;
import dev.gamepulse.repository.GameRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class FavoriteService {
    private final FavoriteRepository favorites;
    private final GameRepository games;
    private final DeliveryRepository deliveries;

    public FavoriteService(FavoriteRepository favorites, GameRepository games, DeliveryRepository deliveries) {
        this.favorites = favorites;
        this.games = games;
        this.deliveries = deliveries;
    }

    public List<GameView> games() {
        return favorites.games();
    }

    public boolean contains(long gameId) {
        return favorites.existsById(gameId);
    }

    @Transactional
    public void setFavorite(long gameId, boolean enabled) {
        games.lockById(gameId).orElseThrow(GameNotFoundException::new);
        if (enabled) {
            favorites.add(gameId);
        } else {
            favorites.remove(gameId);
            deliveries.cancelForGame(gameId);
        }
    }
}
