package com.usc.boardgames.gousc.repository;

import com.usc.boardgames.gousc.model.entity.Game;
import com.usc.boardgames.gousc.model.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface GameRepository extends JpaRepository<Game, Long> {

    // Los jugadores son LAZY: el EntityGraph los trae en el mismo SELECT (evita N+1)
    @EntityGraph(attributePaths = {"blackPlayer", "whitePlayer", "winner", "reservedFor"})
    <S extends Game> Page<S> findAll(Example<S> example, Pageable pageable);

    @EntityGraph(attributePaths = {"blackPlayer", "whitePlayer", "winner", "reservedFor"})
    Optional<Game> findById(Long id);

    @EntityGraph(attributePaths = {"blackPlayer", "whitePlayer", "winner", "reservedFor"})
    List<Game> findByBlackPlayerOrWhitePlayerOrderByCreatedAtDesc(User blackPlayer, User whitePlayer);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Game g where g.id = :id")
    Optional<Game> findForUpdate(Long id);

    @Query("""
            select g from Game g where g.matchmaking = true
            and g.status in (com.usc.boardgames.gousc.model.entity.GameStatus.WAITING, com.usc.boardgames.gousc.model.entity.GameStatus.ACTIVE)
            and (g.blackPlayer.id = :userId or g.whitePlayer.id = :userId)
            order by g.id desc
            """)
    List<Game> findCurrentMatch(Long userId, Limit limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select g from Game g join g.blackPlayer rival
            where g.matchmaking = true and g.status = com.usc.boardgames.gousc.model.entity.GameStatus.WAITING
            and rival.id <> :userId and rival.elo between :minElo and :maxElo
            order by g.id
            """)
    List<Game> findWaitingMatch(Long userId, int minElo, int maxElo, Limit limit);
}
