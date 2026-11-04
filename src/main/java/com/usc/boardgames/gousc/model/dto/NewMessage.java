package com.usc.boardgames.gousc.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo para enviar un mensaje. recipientId solo se usa en los privados (POST /messages). */
public record NewMessage(Long recipientId, @NotBlank @Size(min = 1, max = 1000) String content) {
}
