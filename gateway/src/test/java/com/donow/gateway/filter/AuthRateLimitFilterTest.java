package com.donow.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class AuthRateLimitFilterTest {

    private final GatewayErrorWriter errorWriter = new GatewayErrorWriter(new ObjectMapper());

    @Test
    void allowsUpToThresholdThenReturns429WithRetryAfter() {
        MutableClock clock = new MutableClock(1_000_000L);
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 2, 60, false, errorWriter, clock);
        AtomicInteger forwarded = new AtomicInteger();
        GatewayFilterChain chain = exchange -> {
            forwarded.incrementAndGet();
            return Mono.empty();
        };

        for (int i = 0; i < 2; i++) {
            MockServerWebExchange ex = postLogin("10.0.0.1");
            filter.filter(ex, chain).block();
            assertThat(ex.getResponse().getStatusCode()).isNull();
            assertThat(ex.getResponse().getHeaders().getFirst("X-RateLimit-Limit")).isEqualTo("2");
        }
        assertThat(forwarded.get()).isEqualTo(2);

        MockServerWebExchange blocked = postLogin("10.0.0.1");
        filter.filter(blocked, chain).block();

        assertThat(forwarded.get()).isEqualTo(2);
        assertThat(blocked.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(blocked.getResponse().getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("60");
        assertThat(blocked.getResponse().getHeaders().getFirst("X-RateLimit-Remaining")).isEqualTo("0");
        assertThat(blocked.getResponse().getBodyAsString().block()).contains("\"status\":429");

        // After window expires, requests are allowed again.
        clock.advanceMillis(60_001L);
        MockServerWebExchange afterWindow = postLogin("10.0.0.1");
        filter.filter(afterWindow, chain).block();
        assertThat(forwarded.get()).isEqualTo(3);
    }

    @Test
    void ignoresOptionsAndNonAuthRoutes() {
        MutableClock clock = new MutableClock(1_000_000L);
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 1, 60, false, errorWriter, clock);
        AtomicInteger forwarded = new AtomicInteger();
        GatewayFilterChain chain = exchange -> {
            forwarded.incrementAndGet();
            return Mono.empty();
        };

        for (int i = 0; i < 5; i++) {
            MockServerWebExchange tasks = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/tasks").remoteAddress(new InetSocketAddress("10.0.0.2", 1234)).build());
            filter.filter(tasks, chain).block();

            MockServerWebExchange preflight = MockServerWebExchange.from(
                    MockServerHttpRequest.options("/api/auth/login").remoteAddress(new InetSocketAddress("10.0.0.2", 1234)).build());
            filter.filter(preflight, chain).block();
        }

        assertThat(forwarded.get()).isEqualTo(10);
        assertThat(filter.bucketCount()).isEqualTo(0);
    }

    @Test
    void ignoresSpoofedXForwardedForWhenTrustProxyFalse() {
        MutableClock clock = new MutableClock(1_000_000L);
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 1, 60, false, errorWriter, clock);
        GatewayFilterChain chain = exchange -> Mono.empty();

        MockServerWebExchange first = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/google")
                        .remoteAddress(new InetSocketAddress("10.0.0.9", 5000))
                        .header("X-Forwarded-For", "1.1.1.1")
                        .build());
        filter.filter(first, chain).block();

        MockServerWebExchange second = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/google")
                        .remoteAddress(new InetSocketAddress("10.0.0.9", 5001))
                        .header("X-Forwarded-For", "2.2.2.2")
                        .build());
        filter.filter(second, chain).block();

        assertThat(second.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    private static MockServerWebExchange postLogin(String ip) {
        return MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login")
                        .remoteAddress(new InetSocketAddress(ip, 44321))
                        .build());
    }

    private static final class MutableClock extends Clock {
        private final AtomicLong millis;

        MutableClock(long initialMillis) {
            this.millis = new AtomicLong(initialMillis);
        }

        void advanceMillis(long delta) {
            millis.addAndGet(delta);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis.get());
        }
    }
}
