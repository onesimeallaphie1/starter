package com.axia.starter.tenant;

/**
 * Entité rattachée à un tenant (une organisation cliente).
 *
 * <p>Une entité qui implémente cette interface est automatiquement cloisonnée par
 * {@link com.axia.starter.service.GenericService} :
 *
 * <ul>
 *   <li>les lectures, listes, paginations et exports ne voient que les lignes du
 *       tenant courant ;</li>
 *   <li>une création reçoit le tenant courant, quelle que soit la valeur envoyée
 *       par le client ;</li>
 *   <li>une mise à jour ne peut pas changer le tenant d'une ligne ;</li>
 *   <li>une ligne d'un autre tenant est introuvable (404), sans fuite
 *       d'information ;</li>
 *   <li>sans tenant courant, toute opération échoue
 *       ({@link com.axia.starter.exceptions.TenantRequiredException}).</li>
 * </ul>
 *
 * <p>La propriété Java doit s'appeler {@value #TENANT_PROPERTY}. Le type de
 * l'identifiant ({@code UUID}, {@code Long}, {@code String}…) doit être celui
 * que le {@link TenantContext} transporte.
 *
 * @param <T> type de l'identifiant du tenant
 */
public interface TenantAware<T> {

    /** Nom de la propriété Java qui porte le tenant. */
    String TENANT_PROPERTY = "tenantId";

    /**
     * @return l'identifiant du tenant propriétaire de la ligne
     */
    T getTenantId();

    /**
     * @param tenantId identifiant du tenant propriétaire de la ligne
     */
    void setTenantId(T tenantId);
}
