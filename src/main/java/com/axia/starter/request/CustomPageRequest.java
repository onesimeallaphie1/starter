package com.axia.starter.request;

import com.axia.starter.exceptions.InvalidSortException;
import com.axia.starter.exceptions.SpecificationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Page, taille et tri d'une requête de lecture.
 *
 * <p>Le tri est multi-colonnes et borné à {@link #MAX_SORT_FIELDS} critères. Pour
 * que le paging soit déterministe, un champ de stabilité est toujours ajouté en
 * fin d'ORDER BY quand le client n'a pas trié dessus : sans lui, deux pages
 * successives peuvent se chevaucher ou laisser des trous.
 *
 * <p>Les mêmes contraintes sont déclarées en Bean Validation et recontrôlées à
 * l'exécution par {@link #toPageable()}. La double vérification est volontaire :
 * l'endpoint {@code GET} construit sa page sans passer par la validation.
 */
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class CustomPageRequest {

    /**
     * Taille de page maximale.
     */
    public static final int MAX_PAGE_SIZE = 100;

    /**
     * Nombre maximal de critères de tri acceptés.
     */
    public static final int MAX_SORT_FIELDS = 3;

    private static final String DEFAULT_STABLE_SORT_FIELD = "id";

    /**
     * Index de page, à partir de 0.
     */
    @Min(0)
    @Builder.Default
    private int page = 0;

    /**
     * Nombre d'éléments par page.
     */
    @Min(1)
    @Max(MAX_PAGE_SIZE)
    @Builder.Default
    private int size = 20;

    /**
     * Critères de tri, dans l'ordre d'application.
     */
    @Valid
    @NotNull
    @Size(max = MAX_SORT_FIELDS)
    @Builder.Default
    private List<SortRequest> sort = new ArrayList<>();

    /**
     * Champ de tri unique, utilisé seulement si {@link #sort} est vide.
     *
     * <p>{@code null} signifie « aucun tri demandé » : le champ de stabilité est
     * alors seul ajouté. Ne pas mettre {@code "id"} par défaut, sinon une entité
     * sans propriété {@code id} (clé composite) verrait toutes ses requêtes
     * rejetées par la liste blanche.
     */
    private String sortBy;

    /**
     * Sens du tri appliqué quand {@link #sortBy} est utilisé.
     */
    @NotNull
    @Builder.Default
    private Sort.Direction direction = Sort.Direction.ASC;

    /**
     * Construit un {@link Pageable} sans liste blanche : aucun champ n'est refusé et
     * {@code id} sert de champ de stabilité.
     *
     * <p>À réserver aux usages programmatiques. Le chemin HTTP passe par
     * {@link #toPageable(Set, String)} pour appliquer la liste blanche du
     * contrôleur.
     *
     * @return la requête paginée
     * @throws SpecificationException  si la page ou la taille est hors bornes
     * @throws InvalidSortException   si un critère de tri est vide
     */
    public Pageable toPageable() {
        return toPageable(Set.of(), DEFAULT_STABLE_SORT_FIELD);
    }

    /**
     * Construit un {@link Pageable} en filtrant les champs de tri.
     *
     * <p>Une liste blanche vide ou {@code null} désactive le contrôle. Sinon, tout
     * champ absent de la liste est refusé — y compris le repli {@link #sortBy} :
     * c'est ce qui permet à une entité sans propriété {@code id} de ne pas être
     * rejetée quand aucun tri n'est demandé.
     *
     * @param allowedFields   champs triables ; vide ou {@code null} pour ne rien restreindre
     * @param stableSortField champ de stabilité ajouté en dernier, ou {@code null} pour aucun
     * @return la requête paginée
     * @throws SpecificationException si la page ou la taille est hors bornes
     * @throws InvalidSortException  si un critère est vide, hors liste, ou trop nombreux
     */
    public Pageable toPageable(Set<String> allowedFields, String stableSortField) {
        validateRuntimeConstraints();

        List<SortRequest> requestedSorts = effectiveSorts();
        Set<String> restrictedFields = allowedFields == null ? Set.of() : Set.copyOf(allowedFields);
        boolean restricted = !restrictedFields.isEmpty();
        List<Sort.Order> orders = new ArrayList<>(requestedSorts.size() + 1);

        for (SortRequest requestedSort : requestedSorts) {
            String field = requestedSort.getField() == null ? "" : requestedSort.getField().trim();
            if (field.isEmpty()) {
                throw new InvalidSortException("Le champ de tri ne peut pas être vide");
            }
            if (restricted && !restrictedFields.contains(field)) {
                throw new InvalidSortException(
                        "Le champ de tri n'est pas autorisé : " + field);
            }
            Sort.Direction sortDirection = requestedSort.getDirection() == null
                    ? Sort.Direction.ASC
                    : requestedSort.getDirection();
            orders.add(new Sort.Order(sortDirection, field));
        }

        if (stableSortField != null && !stableSortField.isBlank()
                && (!restricted || restrictedFields.contains(stableSortField))
                && orders.stream().noneMatch(order -> order.getProperty().equals(stableSortField))) {
            orders.add(Sort.Order.asc(stableSortField));
        }

        return PageRequest.of(page, size, Sort.by(orders));
    }

    /**
     * Interprète {@code sort=name,desc&sort=createdAt,asc} (style Spring MVC).
     *
     * <p>Le découpage se fait sur la virgule du premier au dernier élément, et le
     * découpage par défaut de Spring sur les virgules perdrait la direction. Les
     * paramètres vides ou blancs sont ignorés.
     *
     * @param params valeurs brutes du paramètre de requête {@code sort}
     * @return les critères de tri, dans l'ordre d'apparition
     * @throws InvalidSortException si un champ est vide ou une direction inconnue
     */
    public static List<SortRequest> parseSortParams(List<String> params) {
        if (params == null || params.isEmpty()) {
            return new ArrayList<>();
        }
        List<SortRequest> parsed = new ArrayList<>(params.size());
        for (String param : params) {
            if (param == null || param.isBlank()) {
                continue;
            }
            String[] parts = param.split(",", 2);
            String field = parts[0].trim();
            if (field.isEmpty()) {
                throw new InvalidSortException("Le champ de tri ne peut pas être vide");
            }
            Sort.Direction parsedDirection = Sort.Direction.ASC;
            if (parts.length == 2 && !parts[1].isBlank()) {
                try {
                    parsedDirection = Sort.Direction.fromString(parts[1].trim());
                } catch (IllegalArgumentException exception) {
                    throw new InvalidSortException("Direction de tri invalide : " + parts[1].trim());
                }
            }
            parsed.add(SortRequest.builder().field(field).direction(parsedDirection).build());
        }
        return parsed;
    }

    private List<SortRequest> effectiveSorts() {
        if (sort != null && !sort.isEmpty()) {
            return sort;
        }
        if (sortBy == null) {
            return List.of();
        }
        if (sortBy.isBlank()) {
            throw new InvalidSortException("Le champ de tri ne peut pas être vide");
        }
        return List.of(SortRequest.builder()
                .field(sortBy.trim())
                .direction(direction == null ? Sort.Direction.ASC : direction)
                .build());
    }

    private void validateRuntimeConstraints() {
        if (page < 0) {
            throw new SpecificationException("Le numéro de page doit être supérieur ou égal à 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new SpecificationException("La taille de page doit être comprise entre 1 et " + MAX_PAGE_SIZE);
        }
        if (sort != null && sort.size() > MAX_SORT_FIELDS) {
            throw new InvalidSortException(
                    "Au plus " + MAX_SORT_FIELDS + " champs de tri sont autorisés");
        }
    }
}
