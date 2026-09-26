package com.axia.starter.request;

import com.axia.starter.enums.SearchOperator;
import com.axia.starter.exceptions.InvalidFilterException;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Politique de sécurité des filtres JSON : champs, opérateurs et profondeur
 * autorisés.
 *
 * <p>Elle est appliquée avant toute construction de critères. C'est la seule
 * barrière qui empêche un client d'atteindre une colonne non prévue : sans elle,
 * un nom de champ valide syntaxiquement suffirait à interroger n'importe quelle
 * colonne de la table.
 *
 * <pre>{@code
 * FilterPolicy.builder(getFilterableFields())
 *         .allowedOperators(SearchOperator.EQUALS, SearchOperator.IN)
 *         .maxDepth(3)
 *         .build();
 * }</pre>
 *
 * <p>Les instances sont immuables et sans état : partageables entre requêtes.
 */
public final class FilterPolicy {

    private final Set<String> allowedFields;
    private final Set<SearchOperator> allowedOperators;
    private final int maxConditions;
    private final int maxGroups;
    private final int maxDepth;
    private final int maxValues;

    private FilterPolicy(Builder builder) {
        allowedFields = Set.copyOf(builder.allowedFields);
        allowedOperators = Set.copyOf(builder.allowedOperators);
        maxConditions = builder.maxConditions;
        maxGroups = builder.maxGroups;
        maxDepth = builder.maxDepth;
        maxValues = builder.maxValues;
    }

    /**
     * Crée un constructeur de politique.
     *
     * @param allowedFields colonnes filtrables
     * @return un constructeur de politique
     */
    public static Builder builder(String... allowedFields) {
        return new Builder(Arrays.asList(allowedFields));
    }

    /**
     * Crée un constructeur de politique.
     *
     * @param allowedFields colonnes filtrables
     * @return un constructeur de politique
     */
    public static Builder builder(Collection<String> allowedFields) {
        return new Builder(allowedFields);
    }

    /**
     * Vérifie un arbre de filtres de bout en bout.
     *
     * @param group racine à valider ; {@code null} est accepté
     * @throws InvalidFilterException si un champ, un opérateur ou une limite est
     *                               dépassé
     */
    public void validate(ConditionGroup group) {
        if (group == null) {
            return;
        }
        Counter counter = new Counter();
        validateGroup(group, 1, "root", counter);
    }

    /**
     * Colonnes filtrables.
     *
     * @return les colonnes filtrables, en copie
     */
    public Set<String> getAllowedFields() {
        return allowedFields;
    }

    /**
     * Opérateurs autorisés.
     *
     * @return les opérateurs autorisés, en copie
     */
    public Set<SearchOperator> getAllowedOperators() {
        return allowedOperators;
    }

    private void validateGroup(ConditionGroup group, int depth, String path, Counter counter) {
        if (group == null) {
            throw new InvalidFilterException("Un groupe de filtre ne peut pas être null");
        }
        if (depth > maxDepth) {
            throw new InvalidFilterException("La profondeur maximale des filtres est de " + maxDepth);
        }
        counter.groups++;
        if (counter.groups > maxGroups) {
            throw new InvalidFilterException("Le nombre maximal de groupes de filtres est de " + maxGroups);
        }

        if (group.getConditions() != null) {
            for (int index = 0; index < group.getConditions().size(); index++) {
                counter.conditions++;
                if (counter.conditions > maxConditions) {
                    throw new InvalidFilterException(
                            "Le nombre maximal de conditions de filtre est de " + maxConditions);
                }
                validateCondition(group.getConditions().get(index), path + ".conditions[" + index + "]");
            }
        }

        if (group.getGroups() != null) {
            for (int index = 0; index < group.getGroups().size(); index++) {
                validateGroup(group.getGroups().get(index), depth + 1, path + ".groups[" + index + "]", counter);
            }
        }
    }

    private void validateCondition(FilterRequest condition, String path) {
        if (condition == null) {
            throw new InvalidFilterException(path + " ne peut pas être null");
        }
        String field = normalizeField(condition.getField(), path);
        if (!allowedFields.contains(field)) {
            throw new InvalidFilterException("Le champ de filtre n'est pas autorisé : " + field);
        }
        if (condition.getOperation() == null || !allowedOperators.contains(condition.getOperation())) {
            throw new InvalidFilterException(
                    "L'opérateur de filtre n'est pas autorisé pour le champ " + field);
        }
        if (condition.getValues() != null && condition.getValues().size() > maxValues) {
            throw new InvalidFilterException(
                    "Le nombre maximal de valeurs pour " + field + " est de " + maxValues);
        }
    }

    private String normalizeField(String field, String path) {
        if (field == null || field.isBlank()) {
            throw new InvalidFilterException(path + ".field ne peut pas être vide");
        }
        String normalized = field.trim();
        if (normalized.contains(".")) {
            throw new InvalidFilterException("Les chemins de relation ne sont pas supportés : " + normalized);
        }
        return normalized;
    }

    private static final class Counter {

        private int groups;
        private int conditions;
    }

    /**
     * Assemble une {@link FilterPolicy}. Les valeurs par défaut sont volontairement
     * larges ; une politique n'a d'intérêt que si elle resserre quelque chose.
     */
    public static final class Builder {

        private final Set<String> allowedFields = new LinkedHashSet<>();
        private final Set<SearchOperator> allowedOperators =
                EnumSet.allOf(SearchOperator.class);
        private int maxConditions = 50;
        private int maxGroups = 20;
        private int maxDepth = 5;
        private int maxValues = 100;

        private Builder(Collection<String> allowedFields) {
            if (allowedFields != null) {
                this.allowedFields.addAll(allowedFields);
            }
        }

        /**
         * Ajoute des colonnes filtrables.
         *
         * @param fields colonnes filtrables, ajoutées à celles déjà déclarées
         * @return ce constructeur
         */
        public Builder allowedFields(String... fields) {
            allowedFields.addAll(Arrays.asList(fields));
            return this;
        }

        /**
         * Remplace l'ensemble des opérateurs, initialement tous autorisés.
         *
         * @param operators opérateurs autorisés
         * @return ce constructeur
         */
        public Builder allowedOperators(SearchOperator... operators) {
            allowedOperators.clear();
            allowedOperators.addAll(Arrays.asList(operators));
            return this;
        }

        /**
         * Remplace l'ensemble des opérateurs, initialement tous autorisés.
         *
         * @param operators opérateurs autorisés
         * @return ce constructeur
         */
        public Builder allowedOperators(Collection<SearchOperator> operators) {
            allowedOperators.clear();
            allowedOperators.addAll(operators);
            return this;
        }

        /**
         * Fixe le nombre maximal de conditions.
         *
         * @param maxConditions nombre maximal de conditions sur tout l'arbre
         * @return ce constructeur
         */
        public Builder maxConditions(int maxConditions) {
            this.maxConditions = maxConditions;
            return this;
        }

        /**
         * Fixe le nombre maximal de groupes.
         *
         * @param maxGroups nombre maximal de groupes sur tout l'arbre
         * @return ce constructeur
         */
        public Builder maxGroups(int maxGroups) {
            this.maxGroups = maxGroups;
            return this;
        }

        /**
         * Fixe la profondeur maximale de l'arbre.
         *
         * @param maxDepth profondeur maximale de l'arbre
         * @return ce constructeur
         */
        public Builder maxDepth(int maxDepth) {
            this.maxDepth = maxDepth;
            return this;
        }

        /**
         * Fixe la taille maximale d'une liste de valeurs.
         *
         * @param maxValues taille maximale du tableau {@code values} d'une condition
         * @return ce constructeur
         */
        public Builder maxValues(int maxValues) {
            this.maxValues = maxValues;
            return this;
        }

        /**
         * Assemble la politique.
         *
         * @return la politique assemblée
         * @throws IllegalArgumentException si une limite est nulle ou négative
         */
        public FilterPolicy build() {
            if (maxConditions < 1 || maxGroups < 1 || maxDepth < 1 || maxValues < 1) {
                throw new IllegalArgumentException("Les limites de filtre doivent être positives");
            }
            return new FilterPolicy(this);
        }
    }
}
