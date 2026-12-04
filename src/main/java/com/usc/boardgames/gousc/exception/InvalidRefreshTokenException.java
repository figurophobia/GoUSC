package com.usc.boardgames.gousc.exception;

public class InvalidRefreshTokenException extends Exception {
    public InvalidRefreshTokenException() {
        super("Invalid refresh token");
    }
}
