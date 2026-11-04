package com.usc.boardgames.gousc.controller;

import jakarta.validation.Valid;
import com.fasterxml.jackson.annotation.JsonView;
import com.usc.boardgames.gousc.exception.MessageNotFoundException;
import com.usc.boardgames.gousc.exception.UserNotFoundException;
import com.usc.boardgames.gousc.model.dto.Message;
import com.usc.boardgames.gousc.model.dto.NewMessage;
import com.usc.boardgames.gousc.model.dto.Views;
import com.usc.boardgames.gousc.service.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.MvcUriComponentsBuilder;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

import java.util.List;

@RestController
@RequestMapping("messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messages;

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Message> send(@AuthenticationPrincipal Long userId,
                                        @Valid @RequestBody NewMessage body)
            throws UserNotFoundException {
        if (body.recipientId() == null) {
            throw new IllegalArgumentException("recipientId: es obligatorio en un mensaje privado");
        }
        return created(messages.sendPrivate(userId, body.recipientId(), body.content()));
    }

    @GetMapping(path = "{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Message> get(@PathVariable Long id, @AuthenticationPrincipal Long userId)
            throws MessageNotFoundException {
        return ResponseEntity.ok(messages.get(id, userId));
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<List<Message>> get(
            @AuthenticationPrincipal Long userId,
            @RequestParam("with") Long with,
            @RequestParam(value = "before", required = false) Long before,
            @RequestParam(value = "limit", required = false, defaultValue = "50") int limit
    ) throws UserNotFoundException {
        return withNextCursor(messages.listPrivate(userId, with, before, limit), limit);
    }

    /** 201 con Location /messages/{id}, tanto para privados como para el chat de partida. */
    static ResponseEntity<Message> created(Message message) {
        URI location = MvcUriComponentsBuilder.fromController(MessageController.class)
                .path("/{id}").buildAndExpand(message.id()).toUri();
        return ResponseEntity.created(location).body(message);
    }

    /**
     * Paginación por cursor sin envoltorio en el cuerpo: si la página está llena,
     * la cabecera Link (rel="next") apunta a los mensajes anteriores al más viejo.
     */
    static ResponseEntity<List<Message>> withNextCursor(List<Message> page, int limit) {
        if (page.size() < limit) {
            return ResponseEntity.ok(page);
        }
        String next = ServletUriComponentsBuilder.fromCurrentRequest()
                .replaceQueryParam("before", page.getFirst().id())
                .build().toUriString();
        return ResponseEntity.ok()
                .header(HttpHeaders.LINK, "<" + next + ">; rel=\"next\"")
                .body(page);
    }
}
