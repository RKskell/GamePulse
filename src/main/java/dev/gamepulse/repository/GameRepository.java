package dev.gamepulse.repository;

import dev.gamepulse.domain.Game;
import dev.gamepulse.dto.GameView;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

public interface GameRepository extends Repository<Game, Long> {
    List<GameView> findAllByOrderByNameAsc();

    List<GameView> findByNameContainingIgnoreCaseOrderByNameAsc(String name);

    Optional<GameView> findGameById(long id);
}
