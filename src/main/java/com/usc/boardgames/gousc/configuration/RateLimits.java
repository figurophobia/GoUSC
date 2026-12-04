package com.usc.boardgames.gousc.configuration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;

@Configuration
public class RateLimits implements WebMvcConfigurer, HandlerInterceptor {
    private static final long MINUTE = Duration.ofMinutes(1).toNanos();
    private record Bucket(double tokens, long updated) {}

    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .maximumSize(20_000)
            .expireAfterAccess(Duration.ofMinutes(2))
            .build();

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/auth/login", "/auth/google",
                "/auth/google/link", "/messages", "/games/*/messages");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!"POST".equals(request.getMethod())) return true;

        var auth = SecurityContextHolder.getContext().getAuthentication();
        boolean login = request.getServletPath().startsWith("/auth/");
        if (!login && (auth == null || !(auth.getPrincipal() instanceof Long))) return true;
        String key = login ? "login:" + request.getRemoteAddr() : "chat:" + auth.getPrincipal();
        int capacity = login ? 12 : 30;
        boolean[] allowed = {false};
        buckets.asMap().compute(key, (k, bucket) -> {
            long now = System.nanoTime();
            double available = bucket == null ? capacity
                    : Math.min(capacity, bucket.tokens() + (now - bucket.updated()) * (double) capacity / MINUTE);
            allowed[0] = available >= 1;
            return new Bucket(available - (allowed[0] ? 1 : 0), now);
        });

        if (!allowed[0]) {
            response.setHeader("Retry-After", String.valueOf(60 / capacity));
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Espera unos segundos antes de reintentar");
        }
        return true;
    }
}
