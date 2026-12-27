package dev.gamepulse.repository;

import dev.gamepulse.domain.FavoriteGame;
import dev.gamepulse.dto.GameView;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.List;

public interface FavoriteRepository extends Repository<FavoriteGame, Long> {

    @Query("""
            select new dev.gamepulse.dto.GameView(g.id, g.name, g.steamAppId, g.appStoreId, g.officialNewsUrl)
            from Game g join FavoriteGame f on f.gameId = g.id
            order by g.name, g.id
            """)
    List<GameView> games();

    boolean existsById(Long gameId);

    @Modifying
    @Query(value = """
            INSERT INTO favorite_games (game_id) VALUES (?1)
            ON DUPLICATE KEY UPDATE game_id = game_id
            """, nativeQuery = true)
    void add(long gameId);

    @Modifying
    @Query("delete from FavoriteGame f where f.gameId = ?1")
    void remove(long gameId);
}
