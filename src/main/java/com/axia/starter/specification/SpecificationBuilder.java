package com.axia.starter.specification;

import com.axia.starter.enums.LogicalOperator;
import com.axia.starter.enums.SearchOperator;
import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.FilterRequest;
import org.springframework.data.relational.core.query.Criteria;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * DSL fluide pour composer des {@link Criteria} R2DBC sans JSON.
 *
 * <p>Une recherche s'ouvre par {@link #and()} ou {@link #or()}, qui démarrent le
 * groupe racine, puis s'enchaîne une méthode par condition. Les sous-groupes
 * s'ouvrent avec {@code andGroup()} / {@code orGroup()} et se referment avec
 * {@link GroupBuilder#end()} :
 *
 * <pre>{@code
 * Criteria criteria = SpecificationBuilder.<User>create()
 *         .and()
 *             .eq("status", "ACTIVE")
 *             .orGroup()
 *                 .startsWith("name", "Ali")
 *                 .gt("age", 18)
 *             .end()
 *         .build();
 * }</pre>
 *
 * @param <E> type de l'entité filtrée, porté par {@link GroupBuilder}
 */
public class SpecificationBuilder<E> {

    private final GenericSpecificationBuilder criteriaBuilder;
    private ConditionGroup rootGroup;

    private SpecificationBuilder(GenericSpecificationBuilder criteriaBuilder) {
        this.criteriaBuilder = criteriaBuilder;
    }

    /**
     * Ouvre une recherche avec son propre constructeur de critères.
     *
     * @param <T> type de l'entité filtrée
     * @return un builder sans groupe racine : appeler {@link #and()} ou {@link #or()}
     */
    public static <T> SpecificationBuilder<T> create() {
        return create(new GenericSpecificationBuilder());
    }

    /**
     * Ouvre une recherche en partageant le constructeur de critères du contrôleur.
     *
     * @param criteriaBuilder constructeur mutualisé, non nul
     * @param <T>             type de l'entité filtrée
     * @return un builder sans groupe racine
     * @throws NullPointerException si {@code criteriaBuilder} est nul
     */
    public static <T> SpecificationBuilder<T> create(GenericSpecificationBuilder criteriaBuilder) {
        return new SpecificationBuilder<>(Objects.requireNonNull(criteriaBuilder));
    }

    /**
     * Démarre le groupe racine, toutes les conditions reliées par {@code AND}.
     *
     * @return le constructeur du groupe ouvert
     */
    public GroupBuilder<E> and() {
        rootGroup = newGroup(LogicalOperator.AND);
        return new GroupBuilder<>(this, rootGroup);
    }

    /**
     * Démarre le groupe racine, toutes les conditions reliées par {@code OR}.
     *
     * @return le constructeur du groupe ouvert
     */
    public GroupBuilder<E> or() {
        rootGroup = newGroup(LogicalOperator.OR);
        return new GroupBuilder<>(this, rootGroup);
    }

    /**
     * Traduit l'arbre de conditions en critères R2DBC.
     *
     * @return les critères exécutables
     * @throws IllegalStateException si aucun groupe racine n'a été ouvert
     */
    public Criteria build() {
        return criteriaBuilder.build(rootGroup);
    }

    private ConditionGroup newGroup(LogicalOperator operator) {
        return ConditionGroup.builder()
                .operator(operator)
                .conditions(new ArrayList<>())
                .groups(new ArrayList<>())
                .build();
    }

    /**
     * Collecte les conditions d'un groupe, courant ou imbriqué.
     *
     * <p>Chaque méthode renvoie {@code this} pour permettre l'enchaînement.
     *
     * @param <E> type de l'entité filtrée
     */
    public static final class GroupBuilder<E> {

        private final SpecificationBuilder<E> parent;
        private final ConditionGroup currentGroup;
        private final GroupBuilder<E> parentGroup;

        private GroupBuilder(SpecificationBuilder<E> parent, ConditionGroup group) {
            this(parent, group, null);
        }

        private GroupBuilder(SpecificationBuilder<E> parent, ConditionGroup group, GroupBuilder<E> parentGroup) {
            this.parent = parent;
            this.currentGroup = group;
            this.parentGroup = parentGroup;
        }

        /**
         * Ajoute une égalité stricte.
         *
         * @param field nom de la colonne
         * @param value valeur attendue
         * @return ce groupe
         */
        public GroupBuilder<E> eq(String field, Object value) {
            return add(field, SearchOperator.EQUALS, value, null, null);
        }

        /**
         * Ajoute une inégalité stricte.
         *
         * @param field nom de la colonne
         * @param value valeur à exclure
         * @return ce groupe
         */
        public GroupBuilder<E> ne(String field, Object value) {
            return add(field, SearchOperator.NOT_EQUALS, value, null, null);
        }

        /**
         * Ajoute un {@code LIKE} ; le joker {@code %} est ajouté automatiquement.
         *
         * @param field nom de la colonne
         * @param value motif recherché
         * @return ce groupe
         */
        public GroupBuilder<E> like(String field, String value) {
            return add(field, SearchOperator.LIKE, value, null, null);
        }

        /**
         * Alias de {@link #like(String, String)} : recherche par sous-chaîne.
         *
         * @param field nom de la colonne
         * @param value fragment recherché
         * @return ce groupe
         */
        public GroupBuilder<E> contains(String field, String value) {
            return like(field, value);
        }

        /**
         * Ajoute un préfixe, traduit en {@code LIKE 'valeur%'}.
         *
         * @param field nom de la colonne
         * @param value début recherché
         * @return ce groupe
         */
        public GroupBuilder<E> startsWith(String field, String value) {
            return add(field, SearchOperator.STARTS_WITH, value, null, null);
        }

        /**
         * Ajoute un suffixe, traduit en {@code LIKE '%valeur'}.
         *
         * @param field nom de la colonne
         * @param value fin recherchée
         * @return ce groupe
         */
        public GroupBuilder<E> endsWith(String field, String value) {
            return add(field, SearchOperator.ENDS_WITH, value, null, null);
        }

        /**
         * Exclut les valeurs correspondant à un {@code LIKE}.
         *
         * @param field nom de la colonne
         * @param value motif à exclure
         * @return ce groupe
         */
        public GroupBuilder<E> notLike(String field, String value) {
            return add(field, SearchOperator.NOT_LIKE, value, null, null);
        }

        /**
         * Ajoute une borne basse stricte.
         *
         * @param field nom de la colonne
         * @param value seuil, exclu
         * @return ce groupe
         */
        public GroupBuilder<E> gt(String field, Comparable<?> value) {
            return add(field, SearchOperator.GREATER_THAN, value, null, null);
        }

        /**
         * Ajoute une borne basse inclusive.
         *
         * @param field nom de la colonne
         * @param value seuil, inclus
         * @return ce groupe
         */
        public GroupBuilder<E> gte(String field, Comparable<?> value) {
            return add(field, SearchOperator.GREATER_THAN_OR_EQUAL, value, null, null);
        }

        /**
         * Ajoute une borne haute stricte.
         *
         * @param field nom de la colonne
         * @param value seuil, exclu
         * @return ce groupe
         */
        public GroupBuilder<E> lt(String field, Comparable<?> value) {
            return add(field, SearchOperator.LESS_THAN, value, null, null);
        }

        /**
         * Ajoute une borne haute inclusive.
         *
         * @param field nom de la colonne
         * @param value seuil, inclus
         * @return ce groupe
         */
        public GroupBuilder<E> lte(String field, Comparable<?> value) {
            return add(field, SearchOperator.LESS_THAN_OR_EQUAL, value, null, null);
        }

        /**
         * Ajoute un intervalle borné, bornes incluses.
         *
         * @param field nom de la colonne
         * @param start borne basse
         * @param end   borne haute
         * @return ce groupe
         */
        public GroupBuilder<E> between(String field, Object start, Object end) {
            return add(field, SearchOperator.BETWEEN, start, end, null);
        }

        /**
         * Ajoute une liste d'appartenance.
         *
         * @param field  nom de la colonne
         * @param values valeurs acceptées, copiées defensivement
         * @return ce groupe
         * @throws NullPointerException si {@code values} est nul
         */
        public GroupBuilder<E> in(String field, Collection<?> values) {
            return add(field, SearchOperator.IN, null, null, new ArrayList<>(Objects.requireNonNull(values)));
        }

        /**
         * Variante à arguments variables de {@link #in(String, Collection)}.
         *
         * @param field  nom de la colonne
         * @param values valeurs acceptées
         * @return ce groupe
         * @throws IllegalArgumentException si aucune valeur n'est fournie
         */
        public GroupBuilder<E> in(String field, Object... values) {
            return in(field, List.of(values));
        }

        /**
         * Exclut une liste de valeurs.
         *
         * @param field  nom de la colonne
         * @param values valeurs refusées, copiées defensivement
         * @return ce groupe
         * @throws NullPointerException si {@code values} est nul
         */
        public GroupBuilder<E> notIn(String field, Collection<?> values) {
            return add(field, SearchOperator.NOT_IN, null, null, new ArrayList<>(Objects.requireNonNull(values)));
        }

        /**
         * Variante à arguments variables de {@link #notIn(String, Collection)}.
         *
         * @param field  nom de la colonne
         * @param values valeurs refusées
         * @return ce groupe
         * @throws IllegalArgumentException si aucune valeur n'est fournie
         */
        public GroupBuilder<E> notIn(String field, Object... values) {
            return notIn(field, List.of(values));
        }

        /**
         * Impose {@code IS NULL}.
         *
         * @param field nom de la colonne
         * @return ce groupe
         */
        public GroupBuilder<E> isNull(String field) {
            return add(field, SearchOperator.IS_NULL, null, null, null);
        }

        /**
         * Impose {@code IS NOT NULL}.
         *
         * @param field nom de la colonne
         * @return ce groupe
         */
        public GroupBuilder<E> isNotNull(String field) {
            return add(field, SearchOperator.IS_NOT_NULL, null, null, null);
        }

        /**
         * Ouvre un sous-groupe relié au groupe courant par {@code AND}.
         *
         * @return le constructeur du sous-groupe, à refermer par {@link #end()}
         */
        public GroupBuilder<E> andGroup() {
            return nestedGroup(LogicalOperator.AND);
        }

        /**
         * Ouvre un sous-groupe relié au groupe courant par {@code OR}.
         *
         * @return le constructeur du sous-groupe, à refermer par {@link #end()}
         */
        public GroupBuilder<E> orGroup() {
            return nestedGroup(LogicalOperator.OR);
        }

        /**
         * Referme le sous-groupe courant et rend la main au groupe parent.
         *
         * @return le groupe parent
         * @throws IllegalStateException si appelé sur le groupe racine
         */
        public GroupBuilder<E> end() {
            if (parentGroup == null) {
                throw new IllegalStateException("Cannot end root group");
            }
            return parentGroup;
        }

        /**
         * Traduit l'arbre de conditions en critères R2DBC.
         *
         * @return les critères exécutables
         * @throws IllegalStateException si le groupe racine n'a pas été ouvert
         */
        public Criteria build() {
            return parent.build();
        }

        private GroupBuilder<E> nestedGroup(LogicalOperator operator) {
            ConditionGroup group = ConditionGroup.builder()
                    .operator(operator)
                    .conditions(new ArrayList<>())
                    .groups(new ArrayList<>())
                    .build();
            currentGroup.addGroup(group);
            return new GroupBuilder<>(parent, group, this);
        }

        private GroupBuilder<E> add(String field, SearchOperator operation, Object value,
                                    Object secondValue, List<Object> values) {
            currentGroup.addCondition(FilterRequest.builder()
                    .field(field)
                    .operation(operation)
                    .value(value)
                    .secondValue(secondValue)
                    .values(values)
                    .build());
            return this;
        }
    }
}
