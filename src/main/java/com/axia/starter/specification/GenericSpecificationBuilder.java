package com.axia.starter.specification;

import com.axia.starter.enums.LogicalOperator;
import com.axia.starter.enums.SearchOperator;
import com.axia.starter.exceptions.SpecificationException;
import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.FilterRequest;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Traduit un {@link ConditionGroup} en {@link Criteria} R2DBC.
 *
 * <p>Sans état : une instance est partageable et sûre en concurrence. Le bean
 * fourni par l'auto-configuration peut donc être injecté partout.
 *
 * <p>Chaque sous-groupe est mis entre parenthèses dans le SQL produit, ce qui
 * préserve la priorité des opérateurs quelle que soit la profondeur. Les noms de
 * champs sont validés syntaxiquement — lettres, chiffres et tiret bas — mais
 * <em>ce n'est pas une liste blanche</em> : c'est le rôle de
 * {@link com.axia.starter.request.FilterPolicy}, appliquée en amont par le
 * contrôleur.
 */
public class GenericSpecificationBuilder {

    private static final Pattern FIELD_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    /**
     * Instancié par l'auto-configuration ; la classe est sans état.
     */
    public GenericSpecificationBuilder() {
    }

    /**
     * Traduit un arbre de filtres.
     *
     * @param conditionGroup racine de l'arbre, éventuellement {@code null}
     * @return le critère correspondant, vide si l'arbre ne porte rien
     * @throws com.axia.starter.exceptions.SpecificationException si un champ est
     *                                                        invalide ou une valeur manquante
     */
    public Criteria build(ConditionGroup conditionGroup) {
        if (conditionGroup == null || conditionGroup.isEmpty()) {
            return Criteria.empty();
        }
        return buildCriteriaFromGroup(conditionGroup);
    }

    /**
     * Traduit une liste de conditions reliées par {@code AND}.
     *
     * @param filters conditions à combiner
     * @return le critère correspondant
     * @throws com.axia.starter.exceptions.SpecificationException si une condition est invalide
     */
    public Criteria build(List<FilterRequest> filters) {
        return build(filters, LogicalOperator.AND);
    }

    /**
     * Traduit une liste de conditions reliées par l'opérateur donné.
     *
     * @param filters  conditions à combiner
     * @param operator opérateur reliant les conditions ; {@code null} vaut {@code AND}
     * @return le critère correspondant
     * @throws com.axia.starter.exceptions.SpecificationException si une condition est invalide
     */
    public Criteria build(List<FilterRequest> filters, LogicalOperator operator) {
        if (CollectionUtils.isEmpty(filters)) {
            return Criteria.empty();
        }
        ConditionGroup group = ConditionGroup.builder()
                .operator(operator == null ? LogicalOperator.AND : operator)
                .conditions(filters)
                .build();
        return build(group);
    }

    private Criteria buildCriteriaFromGroup(ConditionGroup group) {
        Criteria result = Criteria.empty();
        LogicalOperator operator = group.getOperator();
        int parts = 0;

        if (group.getConditions() != null) {
            for (FilterRequest filter : group.getConditions()) {
                Criteria criteria = createCriteria(filter);
                result = combine(result, criteria, operator);
                parts++;
            }
        }

        if (group.getGroups() != null) {
            for (ConditionGroup subGroup : group.getGroups()) {
                if (subGroup == null || subGroup.isEmpty()) {
                    continue;
                }
                Criteria subCriteria = buildCriteriaFromGroup(subGroup);
                result = combine(result, subCriteria, operator);
                parts++;
            }
        }

        // L'englobement final n'est pas cosmetique : sans lui, un groupe melangeant
        // conditions et sous-groupes perd la priorite de ses sous-groupes. Pour
        // {and [name], groupe {or [email, city]}} on obtiendrait en effet
        //   name = ? OR (email = ? AND city = ?)
        // au lieu de
        //   (name = ? OR (email = ? OR city = ?))
        // C'est le comportement verifie par CriteriaSqlTest.
        return parts > 1 ? Criteria.empty().and(List.of(result)) : result;
    }

    private Criteria combine(Criteria base, Criteria next, LogicalOperator operator) {
        if (base.isEmpty()) {
            return next;
        }
        return operator == LogicalOperator.OR ? base.or(next) : base.and(next);
    }

    private Criteria createCriteria(FilterRequest filter) {
        if (filter == null) {
            throw new SpecificationException("Une condition de filtre ne peut pas être null");
        }
        if (filter.getOperation() == null) {
            throw new SpecificationException("L'opérateur de filtre ne peut pas être null");
        }

        String field = getField(filter.getField());
        SearchOperator operation = filter.getOperation();
        Criteria.CriteriaStep step = Criteria.where(field);

        return switch (operation) {
            case EQUALS -> filter.getValue() == null ? step.isNull() : step.is(filter.getValue());
            case NOT_EQUALS -> filter.getValue() == null ? step.isNotNull() : step.not(filter.getValue());
            case LIKE -> step.like("%" + escapeLike(requireString(filter, "LIKE")) + "%").ignoreCase(true);
            case STARTS_WITH -> step.like(escapeLike(requireString(filter, "STARTS_WITH")) + "%").ignoreCase(true);
            case ENDS_WITH -> step.like("%" + escapeLike(requireString(filter, "ENDS_WITH"))).ignoreCase(true);
            case NOT_LIKE -> step.notLike("%" + escapeLike(requireString(filter, "NOT_LIKE")) + "%").ignoreCase(true);
            case GREATER_THAN -> step.greaterThan(requireValue(filter, "GREATER_THAN"));
            case GREATER_THAN_OR_EQUAL -> step.greaterThanOrEquals(requireValue(filter, "GREATER_THAN_OR_EQUAL"));
            case LESS_THAN -> step.lessThan(requireValue(filter, "LESS_THAN"));
            case LESS_THAN_OR_EQUAL -> step.lessThanOrEquals(requireValue(filter, "LESS_THAN_OR_EQUAL"));
            case IN -> step.in(requireValues(filter, "IN"));
            case NOT_IN -> step.notIn(requireValues(filter, "NOT_IN"));
            case IS_NULL -> step.isNull();
            case IS_NOT_NULL -> step.isNotNull();
            case BETWEEN -> {
                Object start = requireValue(filter, "BETWEEN");
                Object end = requireSecondValue(filter);
                yield step.between(start, end);
            }
        };
    }

    private Object requireValue(FilterRequest filter, String operation) {
        if (filter.getValue() != null) {
            return filter.getValue();
        }
        if ("BETWEEN".equals(operation)) {
            List<Object> range = rangeValues(filter);
            if (range != null) {
                return range.get(0);
            }
        }
        throw new SpecificationException("L'opérateur " + operation + " requiert une valeur");
    }

    private Object requireSecondValue(FilterRequest filter) {
        if (filter.getSecondValue() != null) {
            return filter.getSecondValue();
        }
        List<Object> range = rangeValues(filter);
        if (range != null) {
            return range.get(1);
        }
        throw new SpecificationException("L'opérateur between requiert value et secondValue");
    }

    private List<Object> rangeValues(FilterRequest filter) {
        List<Object> values = filter.getValues();
        if (values != null && values.size() == 2 && values.get(0) != null && values.get(1) != null) {
            return values;
        }
        return null;
    }

    private List<Object> requireValues(FilterRequest filter, String operation) {
        List<Object> values = filter.getValues();
        if (CollectionUtils.isEmpty(values) && filter.getValue() instanceof List<?> listValue) {
            values = new ArrayList<>(listValue);
        }
        if (CollectionUtils.isEmpty(values)) {
            throw new SpecificationException("L'opérateur " + operation + " requiert une liste values non vide");
        }
        if (values.stream().anyMatch(java.util.Objects::isNull)) {
            throw new SpecificationException("L'opérateur " + operation + " ne peut pas contenir de valeur null");
        }
        return values;
    }

    private String requireString(FilterRequest filter, String operation) {
        Object value = requireValue(filter, operation);
        if (!(value instanceof String text)) {
            throw new SpecificationException("L'opérateur " + operation + " requiert une valeur texte");
        }
        if (text.isBlank()) {
            throw new SpecificationException("L'opérateur " + operation + " requiert une valeur non vide");
        }
        return text;
    }

    /**
     * Échappe les jokers {@code %} et {@code _} ainsi que la barre oblique inverse.
     *
     * <p>Le caractère d'échappement retenu est la barre oblique inverse, qui est
     * celui par défaut de {@code LIKE} sur PostgreSQL, MySQL/MariaDB et H2. Le SQL
     * produit ne comporte pas de clause {@code ESCAPE} explicite, car l'API
     * {@link org.springframework.data.relational.core.query.Criteria} n'en fournit
     * pas. Sur un SGBD qui n'adopte pas ce défaut — SQL Server notamment — un
     * caractère d'échappement explicite serait nécessaire et cette classe devrait
     * être revue avant d'être utilisée sur ce dialecte.
     */
    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private String getField(String field) {
        if (field == null || field.isBlank()) {
            throw new SpecificationException("Le nom du champ ne peut pas être vide");
        }
        String normalized = field.trim();
        if (!FIELD_PATTERN.matcher(normalized).matches()) {
            throw new SpecificationException(
                    "Nom de champ invalide : " + normalized + ". Utilisez une colonne simple ou une requête personnalisée");
        }
        return normalized;
    }
}
