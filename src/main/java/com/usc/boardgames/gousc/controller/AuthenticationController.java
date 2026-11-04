package com.usc.boardgames.gousc.controller;

import com.fasterxml.jackson.annotation.JsonView;
import com.usc.boardgames.gousc.exception.DuplicateUserException;
import com.usc.boardgames.gousc.exception.InvalidRefreshTokenException;
import com.usc.boardgames.gousc.model.dto.Credentials;
import com.usc.boardgames.gousc.model.dto.User;
import com.usc.boardgames.gousc.model.dto.Views;
import com.usc.boardgames.gousc.service.AuthenticationService;
import com.usc.boardgames.gousc.service.UserService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.MvcUriComponentsBuilder;
import org.springframework.web.util.WebUtils;

import java.time.Duration;

@RestController
@RequestMapping("auth")
@RequiredArgsConstructor
public class AuthenticationController {
    private final AuthenticationService authentication;
    private final UserService users;

    /**
     * Con HTTPS la cookie lleva Secure y el prefijo __Secure-. En el despliegue
     * por HTTP en la red local (compose.prod.yaml) se desactiva con AUTH_COOKIE_SECURE=false.
     */
    @Value("${auth.cookie.secure:true}")
    private boolean secureCookie;

    @Value("${auth.refresh.ttl:P7D}")
    private Duration refreshTTL;

    @PostMapping(
            path = "register",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    @PreAuthorize("isAnonymous()")
    @JsonView(Views.Public.class)
    public ResponseEntity<User> register(@Valid @RequestBody User user) throws DuplicateUserException {
        User created = users.create(user);

        return ResponseEntity.created(MvcUriComponentsBuilder.fromMethodName(UserController.class, "get", created.id()).build().toUri())
                .body(created);
    }

    /** 204 con el JWT en la cabecera Authorization y el refresh token en una cookie HttpOnly. */
    @PostMapping(path = "login", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAnonymous()")
    public ResponseEntity<Void> login(@Valid @RequestBody Credentials credentials) {
        return withTokens(authentication.login(credentials));
    }

    // Sin @PreAuthorize: el access token puede haber caducado; aquí la credencial es la cookie
    @PostMapping("refresh")
    public ResponseEntity<Void> refresh(HttpServletRequest request) throws InvalidRefreshTokenException {
        Cookie cookie = WebUtils.getCookie(request, cookieName());

        return withTokens(authentication.refresh(cookie != null ? cookie.getValue() : null));
    }

    @PostMapping("logout")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Long userId) {
        authentication.invalidateTokens(userId);

        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                .build();
    }

    private ResponseEntity<Void> withTokens(AuthenticationService.Tokens tokens) {
        return ResponseEntity.noContent()
                .headers(headers -> headers.setBearerAuth(tokens.accessToken()))
                .header(HttpHeaders.SET_COOKIE, refreshCookie(tokens.refreshToken(), refreshTTL).toString())
                .build();
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        String authPath = MvcUriComponentsBuilder.fromController(AuthenticationController.class).build().toUri().getPath();

        return ResponseCookie.from(cookieName(), value)
                .secure(secureCookie)
                .httpOnly(true)
                .sameSite("Strict")
                .path(authPath)
                .maxAge(maxAge)
                .build();
    }

    private String cookieName() {
        return secureCookie ? "__Secure-RefreshToken" : "RefreshToken";
    }
}
