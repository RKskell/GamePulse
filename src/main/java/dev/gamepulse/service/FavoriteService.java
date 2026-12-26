package dev.gamepulse.service;

import dev.gamepulse.dto.GameView;
import dev.gamepulse.repository.FavoriteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class FavoriteService {
    private final FavoriteRepository favorites;
    private final FeedService feed;

    public FavoriteService(FavoriteRepository favorites, FeedService feed) {
        this.favorites = favorites;
        this.feed = feed;
    }

    public List<GameView> games() {
        return favorites.games();
    }

    public boolean contains(long gameId) {
        return favorites.existsById(gameId);
    }

    @Transactional
    public void setFavorite(long gameId, boolean enabled) {
        feed.game(gameId);
        if (enabled) {
            favorites.add(gameId);
        } else {
            favorites.remove(gameId);
        }
    }
}
