package com.donow.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class InternalPathBlockingWebFilterTest {

    private final InternalPathBlockingWebFilter filter =
            new InternalPathBlockingWebFilter(new GatewayErrorWriter(new ObjectMapper()));

    @Test
    void blocksUnroutedInternalPathWithJson403() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/internal/users").build());
        AtomicBoolean forwarded = new AtomicBoolean(false);
        WebFilterChain chain = current -> {
            forwarded.set(true);
            return current.getResponse().setComplete();
        };

        filter.filter(exchange, chain).block();

        assertThat(forwarded).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchange.getResponse().getBodyAsString().block())
                .contains("\"status\":403")
                .contains("\"path\":\"/internal/users\"");
    }

    @Test
    void blocksNestedInternalPath() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/users/internal/123").build());
        AtomicBoolean forwarded = new AtomicBoolean(false);

        filter.filter(exchange, current -> {
            forwarded.set(true);
            return current.getResponse().setComplete();
        }).block();

        assertThat(forwarded).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void allowsRegularApiPaths() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/users/me").build());
        AtomicBoolean forwarded = new AtomicBoolean(false);

        filter.filter(exchange, current -> {
            forwarded.set(true);
            return current.getResponse().setComplete();
        }).block();

        assertThat(forwarded).isTrue();
    }
}
