package com.usc.boardgames.gousc.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;

/** Construye la página pedida por query string, con un tope de tamaño para que nadie pida ?size=100000. */
final class Paging {
    static final int MAX_SIZE = 100;

    private Paging() {}

    /** sort admite "campo" (ascendente) o "-campo" (descendente). */
    static PageRequest of(int page, int size, List<String> sort) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_SIZE),
                Sort.by(sort.stream()
                        .map(key -> key.startsWith("-")
                                ? Sort.Order.desc(key.substring(1))
                                : Sort.Order.asc(key))
                        .toList()));
    }
}
