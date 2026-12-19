package com.donow.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtAuthenticationFilterTest {

    private static final String SECRET = "gateway-unit-test-secret-key-32-bytes-min";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    private final JwtAuthenticationFilter filter =
            new JwtAuthenticationFilter(SECRET, new GatewayErrorWriter(new ObjectMapper()));

    @Test
    void injectsVerifiedIdentityAndStripsSpoofedHeaders() {
        String userId = UUID.randomUUID().toString();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(userId))
                        .header("X-User-Id", UUID.randomUUID().toString())
                        .header("X-User-Role", "SPOOFED")
                        .header("X-Internal-Service-Key", "spoofed-key")
                        .build());

        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        filter.filter(exchange, capture(forwarded)).block();

        HttpHeaders headers = forwarded.get().getRequest().getHeaders();
        assertThat(headers.getFirst("X-User-Id")).isEqualTo(userId);
        assertThat(headers.getFirst("X-User-Email")).isEqualTo("ada@example.com");
        assertThat(headers.getFirst("X-User-Role")).isEqualTo("USER");
        assertThat(headers.containsKey("X-Internal-Service-Key")).isFalse();
        assertThat(headers.containsKey(HttpHeaders.AUTHORIZATION)).isFalse();
    }

    @Test
    void rejectsMissingTokenWithJson401() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/tasks").build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, capture(forwarded)).block();

        assertThat(forwarded.get()).isNull();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE))
                .isEqualTo("Bearer");
        assertThat(exchange.getResponse().getBodyAsString().block())
                .contains("\"status\":401")
                .contains("\"path\":\"/api/tasks\"");
    }

    @Test
    void rejectsInvalidToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt")
                        .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, capture(forwarded)).block();

        assertThat(forwarded.get()).isNull();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsExpiredToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken())
                        .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, capture(forwarded)).block();

        assertThat(forwarded.get()).isNull();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void allowsPublicRoutesWithoutTokenAndStripsIdentityHeaders() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login")
                        .header("X-User-Id", UUID.randomUUID().toString())
                        .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, capture(forwarded)).block();

        assertThat(forwarded.get()).isNotNull();
        assertThat(forwarded.get().getRequest().getHeaders().containsKey("X-User-Id")).isFalse();
    }

    @Test
    void allowsGoogleSignInPostWithoutToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/google").build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, capture(forwarded)).block();

        assertThat(forwarded.get()).isNotNull();
    }

    @Test
    void googleSignInIsPublicForPostOnly() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/auth/google").build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, capture(forwarded)).block();

        assertThat(forwarded.get()).isNull();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void allowsCorsPreflightWithoutToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.options("/api/tasks").build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, capture(forwarded)).block();

        assertThat(forwarded.get()).isNotNull();
    }

    @Test
    void blocksInternalPathsEvenWithValidToken() {
        String userId = UUID.randomUUID().toString();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/users/internal/123")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(userId))
                        .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, capture(forwarded)).block();

        assertThat(forwarded.get()).isNull();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("\"status\":403");
    }

    @Test
    void rejectsNonAccessTokens() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenWithType("refresh"))
                        .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, capture(forwarded)).block();

        assertThat(forwarded.get()).isNull();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsShortSecretsAtConstructionTime() {
        assertThatThrownBy(() -> new JwtAuthenticationFilter("short",
                new GatewayErrorWriter(new ObjectMapper())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    void allowsSwaggerApiDocsAndLandingPageWithoutToken() {
        AtomicReference<ServerWebExchange> swaggerForwarded = new AtomicReference<>();
        filter.filter(MockServerWebExchange.from(
                        MockServerHttpRequest.get("/swagger-ui/index.html").build()),
                capture(swaggerForwarded)).block();
        assertThat(swaggerForwarded.get()).isNotNull();

        AtomicReference<ServerWebExchange> docsForwarded = new AtomicReference<>();
        filter.filter(MockServerWebExchange.from(
                        MockServerHttpRequest.get("/v3/api-docs/auth").build()),
                capture(docsForwarded)).block();
        assertThat(docsForwarded.get()).isNotNull();

        AtomicReference<ServerWebExchange> landingForwarded = new AtomicReference<>();
        filter.filter(MockServerWebExchange.from(
                        MockServerHttpRequest.get("/").build()),
                capture(landingForwarded)).block();
        assertThat(landingForwarded.get()).isNotNull();
    }

    @Test
    void keepsApiRoutesProtected() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/users/me").build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, capture(forwarded)).block();

        assertThat(forwarded.get()).isNull();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("\"status\":401");
    }

    private GatewayFilterChain capture(AtomicReference<ServerWebExchange> forwarded) {
        return exchange -> {
            forwarded.set(exchange);
            return Mono.empty();
        };
    }

    private String accessToken(String userId) {
        return tokenWithType("access", userId, Instant.now().plusSeconds(3600));
    }

    private String expiredToken() {
        return tokenWithType("access", UUID.randomUUID().toString(), Instant.now().minusSeconds(60));
    }

    private String tokenWithType(String type) {
        return tokenWithType(type, UUID.randomUUID().toString(), Instant.now().plusSeconds(3600));
    }

    private String tokenWithType(String type, String userId, Instant expiry) {
        return Jwts.builder()
                .subject(userId)
                .claim("email", "ada@example.com")
                .claim("role", "USER")
                .claim("typ", type)
                .issuedAt(Date.from(Instant.now().minusSeconds(120)))
                .expiration(Date.from(expiry))
                .signWith(KEY, Jwts.SIG.HS256)
                .compact();
    }
}
