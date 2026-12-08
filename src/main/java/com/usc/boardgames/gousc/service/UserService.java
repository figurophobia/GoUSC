package com.usc.boardgames.gousc.service;

import com.usc.boardgames.gousc.exception.DuplicateUserException;
import com.usc.boardgames.gousc.exception.UserNotFoundException;
import com.usc.boardgames.gousc.model.dto.User;
import com.usc.boardgames.gousc.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsPasswordService;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.usc.boardgames.gousc.utils.patch.JsonPatch;
import com.usc.boardgames.gousc.utils.patch.JsonPatchOperation;
import jakarta.validation.Validator;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Set;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class UserService implements UserDetailsService, UserDetailsPasswordService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    private static final Set<String> EDITABLE = Set.of("/username", "/email", "/password");

    @Transactional
    public User create(User user) throws DuplicateUserException {
        var existing = userRepository.findByUsername(user.username());
        if (existing.isPresent()) {
            throw new DuplicateUserException(existing.get());
        }
        return User.from(userRepository.save(com.usc.boardgames.gousc.model.entity.User.from(user, passwordEncoder)));
    }

    public User get(Long id) throws UserNotFoundException {
        var user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(String.valueOf(id)));
        return User.from(user);
    }

    /** Spring Security busca aquí al usuario al hacer login (AuthenticationManager). */
    @Override
    public com.usc.boardgames.gousc.model.entity.User loadUserByUsername(String username) throws UsernameNotFoundException {
        return userRepository.findByUsername(username).orElseThrow(() -> new UsernameNotFoundException(username));
    }

    /** Guarda el nuevo hash cuando Spring re-cifra una contraseña antigua tras un login correcto. */
    @Override
    @Transactional
    public UserDetails updatePassword(UserDetails user, String newPassword) {
        var entity = (com.usc.boardgames.gousc.model.entity.User) user;
        return userRepository.save(entity.setPassword(newPassword));
    }

    public Page<User> get(PageRequest page) {
        return userRepository.findAll(page).map(User::publicFrom);
    }

    /**
     * Modifica el perfil con JSON-Patch (RFC 6902). El parche se aplica sobre los únicos
     * campos editables; el resto (elo, victorias...) no se pueden tocar desde la API.
     */
    @Transactional
    public User update(Long id, List<JsonPatchOperation> patch) throws UserNotFoundException, DuplicateUserException {
        var user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(String.valueOf(id)));
        for (var op : patch) {
            if (op.path() == null || !EDITABLE.contains(op.path().toString())) {
                throw new IllegalArgumentException("Solo se pueden modificar " + EDITABLE);
            }
        }
        ObjectNode document = objectMapper.createObjectNode()
                .put("username", user.getUsername())
                .put("email", user.getEmail());
        User changes = objectMapper.treeToValue(JsonPatch.apply(patch, document), User.class);

        // Las mismas restricciones del DTO (@NotBlank, @Size, @Email) que en el registro
        for (String field : changes.password() != null
                ? List.of("username", "email", "password") : List.of("username", "email")) {
            var violations = validator.validateProperty(changes, field);
            if (!violations.isEmpty()) {
                throw new IllegalArgumentException(field + ": " + violations.iterator().next().getMessage());
            }
        }
        if (!changes.username().equals(user.getUsername())) {
            var existing = userRepository.findByUsername(changes.username());
            if (existing.isPresent()) {
                throw new DuplicateUserException(existing.get());
            }
            user.setUsername(changes.username());
        }
        user.setEmail(changes.email());
        if (changes.password() != null) {
            user.setPassword(passwordEncoder.encode(changes.password()));
        }
        return User.from(userRepository.save(user));
    }


    /**
     * Registra el resultado de una partida rankeada: victoria/derrota y
     * ajuste de ELO para ambos jugadores.
     */
    @Transactional
    public void recordResult(com.usc.boardgames.gousc.model.entity.User winner,
                             com.usc.boardgames.gousc.model.entity.User loser,
                             int winnerDelta, int loserDelta) {
        winner.setWins(winner.getWins() + 1).setElo(winner.getElo() + winnerDelta);
        loser.setLosses(loser.getLosses() + 1).setElo(loser.getElo() + loserDelta);
        userRepository.save(winner);
        userRepository.save(loser);
    }

    public com.usc.boardgames.gousc.model.entity.User entity(Long id) throws UserNotFoundException {
        return userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(String.valueOf(id)));
    }
}
