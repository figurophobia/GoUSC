package com.usc.boardgames.gousc.controller;

import jakarta.validation.Valid;
import com.fasterxml.jackson.annotation.JsonView;
import com.usc.boardgames.gousc.exception.GameFullException;
import com.usc.boardgames.gousc.exception.GameNotFoundException;
import com.usc.boardgames.gousc.exception.GameStateException;
import com.usc.boardgames.gousc.exception.InvalidMoveException;
import com.usc.boardgames.gousc.exception.NotAPlayerException;
import com.usc.boardgames.gousc.exception.UserNotFoundException;
import com.usc.boardgames.gousc.model.dto.Game;
import com.usc.boardgames.gousc.model.dto.Message;
import com.usc.boardgames.gousc.model.dto.Move;
import com.usc.boardgames.gousc.model.dto.NewGame;
import com.usc.boardgames.gousc.model.dto.NewMessage;
import com.usc.boardgames.gousc.model.dto.Views;
import com.usc.boardgames.gousc.model.entity.GameMode;
import com.usc.boardgames.gousc.model.entity.GameStatus;
import com.usc.boardgames.gousc.service.GameService;
import com.usc.boardgames.gousc.service.GameEvents;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import com.usc.boardgames.gousc.service.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("games")
@RequiredArgsConstructor
public class GameController {

    private final GameService games;
    private final GameEvents events;
    private final MessageService messages;

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Game> create(@AuthenticationPrincipal Long userId,
                                       @Valid @RequestBody NewGame request)
            throws UserNotFoundException {
        Game created = games.create(userId, request.boardSize(), request.mode());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("matchmaking")
    @JsonView(Views.Public.class)
    public Game findOpponent(@AuthenticationPrincipal Long userId) throws UserNotFoundException {
        return games.findOpponent(userId);
    }

    @GetMapping(path = "{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter observe(@PathVariable Long id, jakarta.servlet.http.HttpServletResponse response)
            throws GameNotFoundException {
        games.get(id);
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");
        return events.subscribe(id);
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Page<Game>> get(
            @RequestParam(value = "status", required = false) GameStatus status,
            @RequestParam(value = "mode", required = false) GameMode mode,
            @RequestParam(value = "page", required = false, defaultValue = "0") int page,
            @RequestParam(value = "size", required = false, defaultValue = "20") int pagesize,
            @RequestParam(value = "sort", required = false, defaultValue = "-createdAt") List<String> sort
    ) {
        return ResponseEntity.ok(games.list(status, mode,
                PageRequest.of(page, pagesize,
                        Sort.by(sort.stream()
                                .map(key -> key.startsWith("-")
                                        ? Sort.Order.desc(key.substring(1))
                                        : Sort.Order.asc(key))
                                .toList()))
        ));
    }

    @GetMapping(path = "{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Game> get(@PathVariable Long id) throws GameNotFoundException {
        return ResponseEntity.ok(games.get(id));
    }

    /** Unirse a una partida: el jugador autenticado ocupa el hueco de las blancas. */
    @PostMapping(path = "{id}/players", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Game> join(@PathVariable Long id,
                                     @AuthenticationPrincipal Long userId)
            throws GameNotFoundException, GameFullException, GameStateException, UserNotFoundException {
        return ResponseEntity.ok(games.join(id, userId));
    }

    /**
     * Revancha de una partida terminada: crea una sala reservada para el rival (201)
     * o, si el rival ya la ofreció, la acepta y empieza la partida.
     */
    @PostMapping(path = "{id}/rematch", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Game> rematch(@PathVariable Long id, @AuthenticationPrincipal Long userId)
            throws GameNotFoundException, GameStateException, NotAPlayerException, UserNotFoundException {
        Game offer = games.rematch(id, userId);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/games/{id}").buildAndExpand(offer.id()).toUri();
        return offer.status() == com.usc.boardgames.gousc.model.entity.GameStatus.WAITING
                ? ResponseEntity.created(location).body(offer)
                : ResponseEntity.ok().location(location).body(offer);
    }

    /** Abandonar una partida: cada jugador solo puede sacarse a sí mismo. */
    @DeleteMapping(path = "{id}/players/{userId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("#userId == principal")
    @JsonView(Views.Public.class)
    public ResponseEntity<Game> leave(@PathVariable Long id, @PathVariable Long userId)
            throws GameNotFoundException, GameStateException, NotAPlayerException {
        return ResponseEntity.ok(games.leave(id, userId));
    }

    @PostMapping(path = "{id}/moves", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Game> move(@PathVariable Long id,
                                     @AuthenticationPrincipal Long userId,
                                     @Valid @RequestBody Move move)
            throws GameNotFoundException, GameStateException, InvalidMoveException, NotAPlayerException {
        return ResponseEntity.ok(games.playMove(id, userId, move));
    }

    @GetMapping(path = "{id}/messages", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<List<Message>> getMessages(
            @PathVariable Long id,
            @RequestParam(value = "before", required = false) Long before,
            @RequestParam(value = "limit", required = false, defaultValue = "50") int limit
    ) throws GameNotFoundException {
        List<Message> page = messages.listGame(id, before, limit);
        return MessageController.withNextCursor(page, limit);
    }

    @PostMapping(path = "{id}/messages", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Message> sendMessage(@PathVariable Long id,
                                               @AuthenticationPrincipal Long userId,
                                               @Valid @RequestBody NewMessage body)
            throws GameNotFoundException, GameStateException, NotAPlayerException, UserNotFoundException {
        return MessageController.created(messages.sendGame(id, userId, body.content()));
    }
}
