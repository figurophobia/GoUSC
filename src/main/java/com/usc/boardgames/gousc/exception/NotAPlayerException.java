package com.usc.boardgames.gousc.exception;

import lombok.Getter;

@Getter
public class NotAPlayerException extends Exception {
    private final Long gameId;

    public NotAPlayerException(Long gameId) {
        super("Not a player of game " + gameId);
        this.gameId = gameId;
    }
}
