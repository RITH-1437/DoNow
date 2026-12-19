package com.donow.gateway.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/**
 * Reactive gateway authentication filter.
 *
 * <p>Always strips client-supplied identity/internal headers, rejects external calls to
 * {@code /internal/**}, allows Swagger/OpenAPI and the documented public routes, and otherwise verifies
 * the HS256 access token before injecting verified {@code X-User-*} headers downstream.
 */
@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_EMAIL = "X-User-Email";
    public static final String HEADER_USER_ROLE = "X-User-Role";
    public static final String HEADER_INTERNAL_SERVICE_KEY = "X-Internal-Service-Key";

    public static final int FILTER_ORDER = -100;

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Set<String> PUBLIC_POST_PATHS = Set.of(
            "/api/auth/register",
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/auth/google");
    private static final Set<String> PUBLIC_GET_PATHS = Set.of(
            "/",
            "/index.html",
            "/favicon.ico",
            "/swagger-ui.html",
            "/v3/api-docs",
            "/actuator/health",
            "/actuator/info");
    private static final List<String> PUBLIC_GET_PREFIXES = List.of(
            "/swagger-ui/",
            "/v3/api-docs/",
            "/webjars/");

    private final SecretKey signingKey;
    private final GatewayErrorWriter errorWriter;

    public JwtAuthenticationFilter(@Value("${jwt.secret:}") String secret, GatewayErrorWriter errorWriter) {
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET must be at least 32 bytes when encoded as UTF-8 for HS256");
        }
        this.signingKey = Keys.hmacShaKeyFor(secretBytes);
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest incoming = exchange.getRequest();
        HttpMethod method = incoming.getMethod();
        String path = incoming.getURI().getPath();

        // Never trust identity or internal headers coming from outside the gateway.
        ServerHttpRequest sanitizedRequest = incoming.mutate()
                .headers(headers -> {
                    headers.remove(HEADER_USER_ID);
                    headers.remove(HEADER_USER_EMAIL);
                    headers.remove(HEADER_USER_ROLE);
                    headers.remove(HEADER_INTERNAL_SERVICE_KEY);
                })
                .build();
        ServerWebExchange sanitizedExchange = exchange.mutate().request(sanitizedRequest).build();

        if (HttpMethod.OPTIONS.equals(method)) {
            return chain.filter(sanitizedExchange);
        }
        if (isInternalPath(path)) {
            return errorWriter.write(sanitizedExchange, HttpStatus.FORBIDDEN,
                    "Access to internal endpoints is not allowed");
        }
        if (isPublicRoute(method, path)) {
            return chain.filter(sanitizedExchange);
        }

        String authorization = sanitizedRequest.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            return errorWriter.write(sanitizedExchange, HttpStatus.UNAUTHORIZED, "Authentication required");
        }

        String token = authorization.substring(BEARER_PREFIX.length()).trim();
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            if (!"access".equals(claims.get("typ", String.class))) {
                throw new JwtException("Not an access token");
            }
            String userId = claims.getSubject();
            String email = claims.get("email", String.class);
            String role = claims.get("role", String.class);
            if (userId == null || email == null || role == null) {
                throw new JwtException("Access token is missing required claims");
            }

            ServerHttpRequest authenticatedRequest = sanitizedRequest.mutate()
                    .headers(headers -> {
                        headers.set(HEADER_USER_ID, userId);
                        headers.set(HEADER_USER_EMAIL, email);
                        headers.set(HEADER_USER_ROLE, role);
                        // Services rely on X-User-*; the raw bearer token does not need to travel further.
                        headers.remove(HttpHeaders.AUTHORIZATION);
                    })
                    .build();

            return chain.filter(sanitizedExchange.mutate().request(authenticatedRequest).build());
        } catch (JwtException | IllegalArgumentException ex) {
            return errorWriter.write(sanitizedExchange, HttpStatus.UNAUTHORIZED,
                    "Invalid or expired access token");
        }
    }

    @Override
    public int getOrder() {
        return FILTER_ORDER;
    }

    private boolean isPublicRoute(HttpMethod method, String path) {
        if (HttpMethod.POST.equals(method) && PUBLIC_POST_PATHS.contains(path)) {
            return true;
        }
        if (!HttpMethod.GET.equals(method) && !HttpMethod.HEAD.equals(method)) {
            return false;
        }
        if (PUBLIC_GET_PATHS.contains(path)) {
            return true;
        }
        return PUBLIC_GET_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private boolean isInternalPath(String path) {
        return path.equals("/internal")
                || path.startsWith("/internal/")
                || path.contains("/internal/");
    }
}
