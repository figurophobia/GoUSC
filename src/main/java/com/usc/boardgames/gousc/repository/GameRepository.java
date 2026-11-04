package com.usc.boardgames.gousc.repository;

import com.usc.boardgames.gousc.model.entity.Game;
import com.usc.boardgames.gousc.model.entity.User;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GameRepository extends JpaRepository<Game, Long> {

    // Los jugadores son LAZY: el EntityGraph los trae en el mismo SELECT (evita N+1)
    @EntityGraph(attributePaths = {"blackPlayer", "whitePlayer", "winner"})
    <S extends Game> Page<S> findAll(Example<S> example, Pageable pageable);

    @EntityGraph(attributePaths = {"blackPlayer", "whitePlayer", "winner"})
    Optional<Game> findById(Long id);

    @EntityGraph(attributePaths = {"blackPlayer", "whitePlayer", "winner"})
    List<Game> findByBlackPlayerOrWhitePlayerOrderByCreatedAtDesc(User blackPlayer, User whitePlayer);
}
