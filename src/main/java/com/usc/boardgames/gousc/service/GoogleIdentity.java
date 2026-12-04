package com.usc.boardgames.gousc.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

@Component
public class GoogleIdentity {
    private final String clientId;
    private final NimbusJwtDecoder decoder;

    public GoogleIdentity(@Value("${auth.google.client-id:}") String clientId) {
        this.clientId = clientId;
        if (clientId.isBlank()) {
            decoder = null;
            return;
        }
        decoder = NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
        var timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setAllowEmptyExpiryClaim(false);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamps, this::validateClaims));
    }

    public String clientId() {
        return clientId;
    }

    public Jwt verify(String credential, String nonce) {
        if (decoder == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        try {
            Jwt jwt = decoder.decode(credential);
            if (nonce != null && nonce.equals(jwt.getClaimAsString("nonce"))) return jwt;
        } catch (JwtException | IllegalArgumentException ignored) {
            // La credencial de Google nunca se registra ni se devuelve al cliente.
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No se pudo verificar el acceso con Google");
    }

    private OAuth2TokenValidatorResult validateClaims(Jwt jwt) {
        String issuer = jwt.getClaimAsString("iss");
        if (("https://accounts.google.com".equals(issuer) || "accounts.google.com".equals(issuer))
                && jwt.getAudience() != null && jwt.getAudience().contains(clientId)
                && (jwt.getAudience().size() == 1 || clientId.equals(jwt.getClaimAsString("azp")))
                && jwt.getSubject() != null && !jwt.getSubject().isBlank()) {
            return OAuth2TokenValidatorResult.success();
        }
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Identidad de Google inválida", null));
    }
}
