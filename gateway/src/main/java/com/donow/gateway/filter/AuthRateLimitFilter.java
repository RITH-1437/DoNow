package com.donow.gateway.filter;

import org.springframework.beans.factory.annotation.Autowired;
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

import java.net.InetSocketAddress;
import java.time.Clock;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bounded in-memory fixed-window rate limiter for public auth endpoints.
 *
 * <p>Applies strictly to {@code POST} requests on {@code /api/auth/login}, {@code /api/auth/register},
 * {@code /api/auth/google}, and {@code /api/auth/refresh}. Note: horizontal scaling beyond 1 gateway
 * replica requires a distributed store such as Redis.
 */
@Component
public class AuthRateLimitFilter implements GlobalFilter, Ordered {

    public static final int FILTER_ORDER = JwtAuthenticationFilter.FILTER_ORDER - 10;

    static final int MAX_TRACKED_KEYS = 10_000;

    private static final Set<String> RATE_LIMITED_POST_PATHS = Set.of(
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/google",
            "/api/auth/refresh");

    private final boolean enabled;
    private final int maxRequests;
    private final long windowMs;
    private final boolean trustProxyHeaders;
    private final GatewayErrorWriter errorWriter;
    private final Clock clock;
    private final ConcurrentHashMap<String, WindowCounter> buckets = new ConcurrentHashMap<>();

    @Autowired
    public AuthRateLimitFilter(
            @Value("${rate-limit.auth.enabled:true}") boolean enabled,
            @Value("${rate-limit.auth.max-requests:20}") int maxRequests,
            @Value("${rate-limit.auth.window-seconds:60}") long windowSeconds,
            @Value("${rate-limit.auth.trust-proxy:false}") boolean trustProxyHeaders,
            GatewayErrorWriter errorWriter) {
        this(enabled, maxRequests, windowSeconds, trustProxyHeaders, errorWriter, Clock.systemUTC());
    }

    AuthRateLimitFilter(boolean enabled,
                        int maxRequests,
                        long windowSeconds,
                        boolean trustProxyHeaders,
                        GatewayErrorWriter errorWriter,
                        Clock clock) {
        this.enabled = enabled;
        this.maxRequests = Math.max(1, maxRequests);
        this.windowMs = Math.max(1L, windowSeconds) * 1000L;
        this.trustProxyHeaders = trustProxyHeaders;
        this.errorWriter = errorWriter;
        this.clock = clock;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!enabled) {
            return chain.filter(exchange);
        }
        ServerHttpRequest request = exchange.getRequest();
        if (!HttpMethod.POST.equals(request.getMethod())) {
            return chain.filter(exchange);
        }
        String path = request.getURI().getPath();
        if (!RATE_LIMITED_POST_PATHS.contains(path)) {
            return chain.filter(exchange);
        }

        long now = clock.millis();
        evictIfNeeded(now);

        String key = resolveClientIp(request) + ":" + path;
        Decision decision = increment(key, now);

        HttpHeaders responseHeaders = exchange.getResponse().getHeaders();
        responseHeaders.set("X-RateLimit-Limit", String.valueOf(maxRequests));
        responseHeaders.set("X-RateLimit-Remaining", String.valueOf(Math.max(0, maxRequests - decision.count())));

        if (!decision.allowed()) {
            long retryAfterSeconds = Math.max(1L, (decision.resetAtMs() - now + 999L) / 1000L);
            responseHeaders.set(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
            return errorWriter.write(exchange, HttpStatus.TOO_MANY_REQUESTS,
                    "Too many authentication attempts. Please try again later.");
        }

        return chain.filter(exchange);
    }

    private Decision increment(String key, long now) {
        final Decision[] result = new Decision[1];
        buckets.compute(key, (k, existing) -> {
            if (existing == null || now >= existing.resetAtMs()) {
                WindowCounter fresh = new WindowCounter(1, now + windowMs);
                result[0] = new Decision(true, 1, fresh.resetAtMs());
                return fresh;
            }
            int next = existing.count() + 1;
            boolean allowed = next <= maxRequests;
            result[0] = new Decision(allowed, next, existing.resetAtMs());
            return allowed ? new WindowCounter(next, existing.resetAtMs()) : existing;
        });
        return result[0];
    }

    void evictIfNeeded(long now) {
        if (buckets.size() < MAX_TRACKED_KEYS) {
            return;
        }
        buckets.entrySet().removeIf(entry -> now >= entry.getValue().resetAtMs());
        if (buckets.size() >= MAX_TRACKED_KEYS) {
            buckets.clear();
        }
    }

    int bucketCount() {
        return buckets.size();
    }

    private String resolveClientIp(ServerHttpRequest request) {
        if (trustProxyHeaders) {
            String forwarded = request.getHeaders().getFirst("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                String firstHop = forwarded.split(",")[0].trim();
                if (!firstHop.isEmpty()) {
                    return firstHop;
                }
            }
        }
        InetSocketAddress remote = request.getRemoteAddress();
        if (remote != null && remote.getAddress() != null) {
            return remote.getAddress().getHostAddress();
        }
        return "unknown";
    }

    @Override
    public int getOrder() {
        return FILTER_ORDER;
    }

    private record WindowCounter(int count, long resetAtMs) {
    }

    private record Decision(boolean allowed, int count, long resetAtMs) {
    }
}
