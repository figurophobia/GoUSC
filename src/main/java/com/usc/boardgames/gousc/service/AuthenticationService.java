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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AuthenticationService {
    private static final SecureRandom RANDOM = new SecureRandom();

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

    /** Bloquea la fila hasta confirmar el consumo y la emisión del reemplazo. */
    @Transactional
    public Tokens refresh(String refreshToken) throws InvalidRefreshTokenException {
        RefreshToken stored = refreshTokenRepository.findByTokenForUpdate(digest(refreshToken == null ? "" : refreshToken))
                .orElseThrow(() -> new InvalidRefreshTokenException());
        refreshTokenRepository.delete(stored);
        if (stored.isExpired()) {
            throw new InvalidRefreshTokenException();
        }
        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new InvalidRefreshTokenException());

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
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        refreshTokenRepository.save(new RefreshToken(digest(token), userId, Instant.now().plus(refreshTTL)));
        return token;
    }

    private static String digest(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
