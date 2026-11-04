package com.usc.boardgames.gousc.exception;

import lombok.Getter;

@Getter
public class MessageNotFoundException extends Exception {
    private final Long messageId;

    public MessageNotFoundException(Long messageId) {
        super("Message not found: " + messageId);
        this.messageId = messageId;
    }
}
