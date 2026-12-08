package com.usc.boardgames.gousc.controller;

import com.fasterxml.jackson.annotation.JsonView;
import com.usc.boardgames.gousc.exception.DuplicateUserException;
import com.usc.boardgames.gousc.exception.UserNotFoundException;
import com.usc.boardgames.gousc.model.dto.Game;
import com.usc.boardgames.gousc.model.dto.User;
import com.usc.boardgames.gousc.model.dto.Views;
import com.usc.boardgames.gousc.service.FriendshipService;
import com.usc.boardgames.gousc.service.GameService;
import com.usc.boardgames.gousc.service.UserService;
import com.usc.boardgames.gousc.utils.patch.JsonPatchOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("users")
@RequiredArgsConstructor
public class UserController {

    private final UserService users;
    private final GameService games;
    private final FriendshipService friendships;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Page<User>> get(
            @RequestParam(value = "page", required = false, defaultValue = "0") int page,
            @RequestParam(value = "size", required = false, defaultValue = "10") int pagesize,
            @RequestParam(value = "sort", required = false, defaultValue = "") List<String> sort
    ) {
        return ResponseEntity.ok(users.get(Paging.of(page, pagesize, sort)));
    }

    @GetMapping(path = "{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<User> get(@PathVariable Long id, Authentication auth) throws UserNotFoundException {
        User user = users.get(id);
        // El email solo lo ve su dueño o un administrador
        boolean own = id.equals(auth.getPrincipal())
                || auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return ResponseEntity.ok(own ? user : user.withoutEmail());
    }

    /** Historial del perfil: resumen de cada partida (el tablero se pide al abrirla). */
    @GetMapping(path = "{id}/games", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Summary.class)
    public ResponseEntity<List<Game>> games(@PathVariable Long id) throws UserNotFoundException {
        return ResponseEntity.ok(games.listByUser(id));
    }

    @GetMapping(path = "{id}/friends", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<List<User>> friends(@PathVariable Long id) throws UserNotFoundException {
        return ResponseEntity.ok(friendships.listFriends(id));
    }

    @PatchMapping(path = "{id}", consumes = "application/json-patch+json", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('ADMIN') or #id == principal")
    @JsonView(Views.Public.class)
    public ResponseEntity<User> update(@PathVariable Long id, @RequestBody List<JsonPatchOperation> patch)
            throws UserNotFoundException, DuplicateUserException {
        return ResponseEntity.ok(users.update(id, patch));
    }
}
