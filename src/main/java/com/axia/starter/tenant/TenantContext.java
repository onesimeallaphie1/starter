package com.axia.starter.tenant;

import com.axia.starter.exceptions.TenantRequiredException;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

import java.util.Objects;

/**
 * Tenant courant, transporté dans le contexte Reactor.
 *
 * <p>En HTTP, {@link com.axia.starter.tenant.web.TenantWebFilter} le renseigne à
 * partir d'un {@link TenantResolver}. Hors requête (tâche planifiée, consommateur
 * de messages…), positionnez-le vous-même :
 *
 * <pre>{@code
 * service.list(group -> group.eq("status", "ACTIVE"))
 *        .contextWrite(TenantContext.withTenant(tenantId));
 * }</pre>
 */
public final class TenantContext {

    /** Clé du tenant dans le contexte Reactor. */
    public static final String KEY = TenantContext.class.getName() + ".TENANT";

    private TenantContext() {
    }

    /**
     * @return le tenant courant, ou un {@link Mono} vide s'il n'y en a pas
     */
    public static Mono<Object> current() {
        return Mono.deferContextual(context -> Mono.justOrEmpty(context.getOrEmpty(KEY)));
    }

    /**
     * @param type type attendu de l'identifiant
     * @param <T>  type attendu de l'identifiant
     * @return le tenant courant, ou un {@link Mono} vide s'il n'y en a pas
     * @throws ClassCastException (dans le flux) si le tenant n'est pas du type attendu
     */
    public static <T> Mono<T> current(Class<T> type) {
        Objects.requireNonNull(type);
        return current().map(type::cast);
    }

    /**
     * @return le tenant courant ; une erreur {@link TenantRequiredException} s'il n'y en a pas
     */
    public static Mono<Object> required() {
        return current().switchIfEmpty(Mono.error(TenantRequiredException::new));
    }

    /**
     * Contexte à passer à {@code contextWrite} pour exécuter un flux dans un tenant.
     *
     * @param tenantId identifiant du tenant, non {@code null}
     * @return un contexte contenant le tenant
     */
    public static Context withTenant(Object tenantId) {
        return Context.of(KEY, Objects.requireNonNull(tenantId, "tenantId"));
    }
}
