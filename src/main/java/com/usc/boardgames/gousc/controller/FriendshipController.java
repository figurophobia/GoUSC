package com.usc.boardgames.gousc.controller;

import jakarta.validation.Valid;
import com.fasterxml.jackson.annotation.JsonView;
import com.usc.boardgames.gousc.exception.DuplicateFriendshipException;
import com.usc.boardgames.gousc.exception.FriendshipNotFoundException;
import com.usc.boardgames.gousc.exception.FriendshipStateException;
import com.usc.boardgames.gousc.exception.UserNotFoundException;
import com.usc.boardgames.gousc.model.dto.Friendship;
import com.usc.boardgames.gousc.model.dto.FriendshipRequest;
import com.usc.boardgames.gousc.model.dto.User;
import com.usc.boardgames.gousc.model.dto.Views;
import com.usc.boardgames.gousc.service.FriendshipService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("friendships")
@RequiredArgsConstructor
public class FriendshipController {

    private final FriendshipService friendships;

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Friendship> request(@AuthenticationPrincipal Long userId,
                                               @Valid @RequestBody FriendshipRequest body)
            throws UserNotFoundException, DuplicateFriendshipException {
        Friendship created = friendships.request(userId, body.addresseeId());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping(path = "{id}/accept", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Friendship> accept(@PathVariable Long id,
                                             @AuthenticationPrincipal Long userId)
            throws FriendshipNotFoundException, FriendshipStateException, UserNotFoundException {
        return ResponseEntity.ok(friendships.accept(id, userId));
    }

    @PostMapping(path = "{id}/reject", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<Friendship> reject(@PathVariable Long id,
                                             @AuthenticationPrincipal Long userId)
            throws FriendshipNotFoundException, FriendshipStateException, UserNotFoundException {
        return ResponseEntity.ok(friendships.reject(id, userId));
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<List<User>> friends(@AuthenticationPrincipal Long userId)
            throws UserNotFoundException {
        return ResponseEntity.ok(friendships.listFriends(userId));
    }

    @GetMapping(path = "pending", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(Views.Public.class)
    public ResponseEntity<List<Friendship>> pending(@AuthenticationPrincipal Long userId)
            throws UserNotFoundException {
        return ResponseEntity.ok(friendships.listPending(userId));
    }
}
