package com.usc.boardgames.gousc.model.dto;

import com.usc.boardgames.gousc.model.entity.BoardSize;
import com.usc.boardgames.gousc.model.entity.GameMode;
import com.usc.boardgames.gousc.model.entity.GameStatus;
import com.usc.boardgames.gousc.model.entity.StoneColor;

import com.fasterxml.jackson.annotation.JsonView;

import java.time.LocalDateTime;

public record Game(
        Long id,
        BoardSize boardSize,
        GameMode mode,
        GameStatus status,
        boolean matchmaking,
        User blackPlayer,
        User whitePlayer,
        User winner,
        User reservedFor,
        Long rematchOf,
        Long rematchId,
        // pesan bastante en un 19×19: el listado del lobby (vista Summary) no los incluye
        @JsonView(Views.Public.class) String boardState,
        @JsonView(Views.Public.class) String moveHistory,
        StoneColor currentTurn,
        Integer consecutivePasses,
        Integer capturesBlack,
        Integer capturesWhite,
        Double komi,
        Double finalScoreBlack,
        Double finalScoreWhite,
        Integer eloChangeBlack,
        Integer eloChangeWhite,
        LocalDateTime createdAt,
        LocalDateTime finishedAt
) {
    public static Game from(com.usc.boardgames.gousc.model.entity.Game game) {
        return new Game(
                game.getId(),
                game.getBoardSize(),
                game.getMode(),
                game.getStatus(),
                Boolean.TRUE.equals(game.getMatchmaking()),
                User.publicFrom(game.getBlackPlayer()),
                game.getWhitePlayer() != null ? User.publicFrom(game.getWhitePlayer()) : null,
                game.getWinner() != null ? User.publicFrom(game.getWinner()) : null,
                game.getReservedFor() != null ? User.publicFrom(game.getReservedFor()) : null,
                game.getRematchOf(),
                game.getRematchId(),
                game.getBoardState(),
                game.getMoveHistory(),
                game.getCurrentTurn(),
                game.getConsecutivePasses(),
                game.getCapturesBlack(),
                game.getCapturesWhite(),
                game.getKomi(),
                game.getFinalScoreBlack(),
                game.getFinalScoreWhite(),
                game.getEloChangeBlack(),
                game.getEloChangeWhite(),
                game.getCreatedAt(),
                game.getFinishedAt()
        );
    }
}
