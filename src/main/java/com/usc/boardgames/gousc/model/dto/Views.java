package com.usc.boardgames.gousc.model.dto;

/**
 * Vistas JSON, de menos a más datos: Summary (listados), Public (todo lo que se puede
 * enseñar) y Private (incluye la contraseña, solo de entrada).
 */
public interface Views {
    interface Summary {}
    interface Public extends Summary {}
    interface Private extends Public {}
}
