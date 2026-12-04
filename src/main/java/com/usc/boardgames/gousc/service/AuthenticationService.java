package com.usc.boardgames.gousc.service;

import com.usc.boardgames.gousc.exception.InvalidRefreshTokenException;
import com.usc.boardgames.gousc.model.dto.Credentials;
import com.usc.boardgames.gousc.model.entity.RefreshToken;
import com.usc.boardgames.gousc.model.entity.User;
import com.usc.boardgames.gousc.repository.RefreshTokenRepository;
import com.usc.boardgames.gousc.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthenticationService {
    private final AuthenticationManager authenticationManager;
    private final JwtEncoder jwtEncoder;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    @Value("${auth.jwt.ttl:PT15M}")
    private Duration tokenTTL;

    @Value("${auth.refresh.ttl:P7D}")
    private Duration refreshTTL;

    /** Access token (JWT, vida corta) + refresh token (opaco, vida larga). */
    public record Tokens(String accessToken, String refreshToken) {}

    /** Comprueba usuario y contraseña (BCrypt) con el AuthenticationManager y emite los tokens. */
    @Transactional
    public Tokens login(Credentials credentials) throws AuthenticationException {
        Authentication auth = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(credentials.username(), credentials.password()));
        User user = (User) auth.getPrincipal();

        return new Tokens(generateToken(user), generateRefreshToken(user.getId()));
    }

    /**
     * Rotación del refresh token: el usado se borra siempre y se emite un par nuevo.
     * Las excepciones checked no hacen rollback, así que el borrado se confirma aunque falle.
     */
    @Transactional
    public Tokens refresh(String refreshToken) throws InvalidRefreshTokenException {
        RefreshToken stored = refreshTokenRepository.findById(refreshToken == null ? "" : refreshToken)
                .orElseThrow(() -> new InvalidRefreshTokenException(refreshToken));
        refreshTokenRepository.delete(stored);
        if (stored.isExpired()) {
            throw new InvalidRefreshTokenException(refreshToken);
        }
        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new InvalidRefreshTokenException(refreshToken));

        return new Tokens(generateToken(user), generateRefreshToken(user.getId()));
    }

    /** Logout: revoca todos los refresh tokens del usuario. */
    @Transactional
    public void invalidateTokens(Long userId) {
        refreshTokenRepository.deleteAllByUserId(userId);
    }

    public String generateToken(User user) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject(String.valueOf(user.getId()))
                .claim("username", user.getUsername())
                .claim("roles", user.getAuthorities().stream()
                        .map(authority -> authority.getAuthority().substring("ROLE_".length())).toList())
                .issuedAt(now)
                .notBefore(now)
                .expiresAt(now.plus(tokenTTL))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    private String generateRefreshToken(Long userId) {
        RefreshToken refreshToken = new RefreshToken(UUID.randomUUID().toString(), userId, Instant.now().plus(refreshTTL));
        return refreshTokenRepository.save(refreshToken).getToken();
    }
}
