package com.usc.boardgames.gousc.filter;

import com.usc.boardgames.gousc.service.AuthenticationService;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Lee el JWT de la cabecera Authorization: Bearer, verifica firma y caducidad
 * y deja al usuario autenticado en el SecurityContextHolder para esta petición.
 */
@Component
@RequiredArgsConstructor
public class JWTFilter extends OncePerRequestFilter {
    private final AuthenticationService authenticationService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String token = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (token == null || !token.startsWith("Bearer ")) {
            chain.doFilter(request, response);
            return;
        }

        try {
            SecurityContextHolder.getContext().setAuthentication(
                    authenticationService.parseJWT(token.replaceFirst("^Bearer ", "")));
        } catch (JwtException | IllegalArgumentException e) {
            // Token inválido o caducado: la petición sigue como anónima y acabará en 401
            SecurityContextHolder.clearContext();
        }

        chain.doFilter(request, response);
    }
}
