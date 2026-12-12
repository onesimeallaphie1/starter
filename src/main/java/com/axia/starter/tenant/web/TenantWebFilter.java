package com.axia.starter.tenant.web;

import com.axia.starter.tenant.TenantContext;
import com.axia.starter.tenant.TenantResolver;
import org.springframework.core.Ordered;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Objects;
import java.util.Optional;

/**
 * Place le tenant de la requête dans le {@link TenantContext}.
 *
 * <p>Ordonné après la chaîne Spring Security (ordre {@code -100}), pour que le
 * {@link TenantResolver} puisse lire l'utilisateur authentifié.
 */
public class TenantWebFilter implements WebFilter, Ordered {

    /** Ordre par défaut : après Spring Security. */
    public static final int DEFAULT_ORDER = 0;

    private final TenantResolver resolver;

    /**
     * @param resolver résolution du tenant d'une requête
     */
    public TenantWebFilter(TenantResolver resolver) {
        this.resolver = Objects.requireNonNull(resolver);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        return resolver.resolve(exchange)
                .<Optional<Object>>map(Optional::of)
                .defaultIfEmpty(Optional.empty())
                .flatMap(tenant -> tenant
                        .map(id -> chain.filter(exchange).contextWrite(TenantContext.withTenant(id)))
                        .orElseGet(() -> chain.filter(exchange)));
    }

    @Override
    public int getOrder() {
        return DEFAULT_ORDER;
    }
}
