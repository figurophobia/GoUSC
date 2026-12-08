package com.usc.boardgames.gousc.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonView;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record User(
        @JsonView(Views.Summary.class) Long id,
        @JsonView(Views.Summary.class) @NotBlank @Size(min = 3, max = 50) String username,
        @JsonView(Views.Private.class) @NotBlank @Size(min = 3) String password,
        /** Solo se envía a su dueño (o a un admin): para los demás va vacío y no se serializa. */
        @JsonView(Views.Public.class) @JsonInclude(JsonInclude.Include.NON_NULL) @Email String email,
        @JsonView(Views.Summary.class) Integer elo,
        @JsonView(Views.Summary.class) Integer wins,
        @JsonView(Views.Summary.class) Integer losses,
        @JsonView(Views.Public.class) LocalDateTime createdAt,
        /** Solo lectura: indica si la cuenta tiene Google vinculado. */
        @JsonView(Views.Public.class) Boolean googleLinked
) {
    public static User from(com.usc.boardgames.gousc.model.entity.User user) {
        return new User(
                user.getId(),
                user.getUsername(),
                user.getPassword(),
                user.getEmail(),
                user.getElo(),
                user.getWins(),
                user.getLosses(),
                user.getCreatedAt(),
                user.getGoogleSubject() != null
        );
    }

    /** El usuario tal como lo ven los demás: sin el email. */
    public static User publicFrom(com.usc.boardgames.gousc.model.entity.User user) {
        return from(user).withoutEmail();
    }

    public User withoutEmail() {
        return new User(id, username, password, null, elo, wins, losses, createdAt, googleLinked);
    }
}
