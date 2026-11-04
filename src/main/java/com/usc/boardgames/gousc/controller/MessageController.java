package com.usc.boardgames.gousc.controller;

import jakarta.validation.Valid;
import com.fasterxml.jackson.annotation.JsonView;
import com.usc.boardgames.gousc.exception.UserNotFoundException;
import com.usc.boardgames.gousc.model.dto.Message;
import com.usc.boardgames.gousc.model.dto.NewMessage;
import com.usc.boardgames.gousc.model.dto.Views;
import com.usc.boardgames.gousc.service.MessageService;
import com.usc.boardgames.gousc.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messages;
    private final UserService users;

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Message> send(@RequestHeader("X-User-Id") Long userId,
                                        @RequestParam("to") Long to,
                                        @Valid @RequestBody NewMessage body)
            throws UserNotFoundException {
        return ResponseEntity.ok(messages.sendPrivate(users.get(userId), to, body.content()));
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<List<Message>> get(
            @RequestHeader("X-User-Id") Long userId,
            @RequestParam("with") Long with,
            @RequestParam(value = "before", required = false) Long before,
            @RequestParam(value = "limit", required = false, defaultValue = "50") int limit
    ) throws UserNotFoundException {
        return withNextCursor(messages.listPrivate(userId, with, before, limit), limit);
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
