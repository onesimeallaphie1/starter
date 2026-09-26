package com.axia.starter.request;

import com.axia.starter.exceptions.InvalidFilterException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Corps de requête commun à tous les endpoints de lecture.
 *
 * <p>Le corps est optionnel : absent, il est remplacé par une instance vide, et
 * seule la pagination par défaut s'applique. Les propriétés inconnues sont
 * ignorées, pour ne pas casser un client plus récent que le serveur.
 *
 * <pre>{@code
 * {
 *   "query": "ada",
 *   "filters": { "operator": "and", "conditions": [ ... ] },
 *   "pagination": { "page": 0, "size": 20, "sort": [ ... ] }
 * }
 * }</pre>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ResourceQuery {

    /**
     * Longueur maximale du terme de recherche plein texte.
     */
    public static final int MAX_QUERY_LENGTH = 200;

    /**
     * Recherche plein texte, appliquée en {@code LIKE} sur les champs déclarés
     * par le contrôleur, combinés en {@code OR} puis {@code AND} avec
     * {@link #filters}.
     */
    @Size(max = MAX_QUERY_LENGTH)
    private String query;

    /**
     * Arbre de filtres structurés.
     */
    @Valid
    private ConditionGroup filters;

    /**
     * Page, taille et tri. Ignoré par les endpoints sans pagination, mais ses
     * contraintes restent vérifiées.
     */
    @Valid
    @NotNull
    @Builder.Default
    private CustomPageRequest pagination = CustomPageRequest.builder().build();

    /**
     * Terme de recherche épuré, avec contrôle de longueur.
     *
     * @return le terme sans espaces superflu, ou une chaîne vide
     * @throws InvalidFilterException si le terme dépasse {@link #MAX_QUERY_LENGTH}
     */
    public String normalizedQuery() {
        String normalized = query == null ? "" : query.trim();
        if (normalized.length() > MAX_QUERY_LENGTH) {
            throw new InvalidFilterException(
                    "La recherche ne peut pas dépasser " + MAX_QUERY_LENGTH + " caractères");
        }
        return normalized;
    }

    /**
     * Filtres de la requête, jamais {@code null}.
     *
     * @return les filtres, ou un groupe vide si absent
     */
    public ConditionGroup filtersOrEmpty() {
        return filters == null ? ConditionGroup.empty() : filters;
    }
}
