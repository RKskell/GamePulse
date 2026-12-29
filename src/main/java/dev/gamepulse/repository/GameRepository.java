package dev.gamepulse.repository;

import dev.gamepulse.domain.Game;
import dev.gamepulse.dto.GameView;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

public interface GameRepository extends Repository<Game, Long> {
    List<GameView> findAllByOrderByNameAsc();

    List<GameView> findByNameContainingIgnoreCaseOrderByNameAsc(String name);

    Optional<GameView> findGameById(long id);

    Optional<Game> findById(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Game g where g.officialNewsUrl = ?1")
    Optional<Game> lockByOfficialNewsUrl(String officialNewsUrl);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Game g where g.id = ?1")
    Optional<Game> lockById(long id);
}
