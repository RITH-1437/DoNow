package com.donow.gateway.filter;

import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Blocks external access to service-internal endpoints before gateway routing.
 *
 * <p>This runs earlier than route matching, so even paths without a configured route (for example
 * {@code /internal/anything}) are rejected with the standard JSON 403 envelope.
 */
@Component
public class InternalPathBlockingWebFilter implements WebFilter, Ordered {

    private final GatewayErrorWriter errorWriter;

    public InternalPathBlockingWebFilter(GatewayErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (path.equals("/internal")
                || path.startsWith("/internal/")
                || path.contains("/internal/")) {
            return errorWriter.write(exchange, HttpStatus.FORBIDDEN,
                    "Access to internal endpoints is not allowed");
        }
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }
}
