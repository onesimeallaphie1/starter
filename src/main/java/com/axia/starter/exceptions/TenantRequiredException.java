package com.axia.starter.exceptions;

/**
 * Opération sur une entité {@link com.axia.starter.tenant.TenantAware} sans tenant
 * courant. Traduite en {@code 403 TENANT_REQUIRED}.
 */
public class TenantRequiredException extends RuntimeException {

    /** Construit l'exception avec le message par défaut. */
    public TenantRequiredException() {
        super("Aucune organisation n'est associée à la requête");
    }
}
