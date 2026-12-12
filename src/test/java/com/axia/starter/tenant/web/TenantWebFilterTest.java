package com.axia.starter.tenant.web;

import com.axia.starter.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TenantWebFilterTest {

    private final MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/"));

    @Test
    void exposesTheResolvedTenantToTheRestOfTheChain() {
        AtomicReference<Optional<Object>> seen = new AtomicReference<>();
        TenantWebFilter filter = new TenantWebFilter(request -> Mono.just("acme"));

        StepVerifier.create(filter.filter(exchange, recording(seen))).verifyComplete();

        assertEquals(Optional.of("acme"), seen.get());
    }

    @Test
    void continuesWithoutTenantWhenNoneIsResolved() {
        AtomicReference<Optional<Object>> seen = new AtomicReference<>();
        TenantWebFilter filter = new TenantWebFilter(request -> Mono.empty());

        StepVerifier.create(filter.filter(exchange, recording(seen))).verifyComplete();

        assertEquals(Optional.empty(), seen.get());
    }

    @Test
    void runsAfterSpringSecurity() {
        assertEquals(0, new TenantWebFilter(request -> Mono.empty()).getOrder());
    }

    private static WebFilterChain recording(AtomicReference<Optional<Object>> seen) {
        return exchange -> TenantContext.current()
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty())
                .doOnNext(seen::set)
                .then();
    }
}
