package com.axia.starter.tenant;

import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Détermine le tenant d'une requête HTTP. À fournir par l'application, par exemple
 * à partir d'une revendication du jeton d'authentification :
 *
 * <pre>{@code
 * @Bean
 * TenantResolver tenantResolver() {
 *     return exchange -> ReactiveSecurityContextHolder.getContext()
 *             .map(security -> security.getAuthentication().getPrincipal())
 *             .ofType(Jwt.class)
 *             .mapNotNull(jwt -> jwt.getClaimAsString("tenant_id"))
 *             .map(UUID::fromString);
 * }
 * }</pre>
 *
 * <p>Dès qu'un bean de ce type existe, le starter enregistre
 * {@link com.axia.starter.tenant.web.TenantWebFilter}, qui place le résultat dans
 * le {@link TenantContext}. Un {@link Mono} vide signifie « pas de tenant » : les
 * entités {@link TenantAware} sont alors refusées.
 */
@FunctionalInterface
public interface TenantResolver {

    /**
     * @param exchange requête en cours
     * @return l'identifiant du tenant, ou un {@link Mono} vide
     */
    Mono<?> resolve(ServerWebExchange exchange);
}
