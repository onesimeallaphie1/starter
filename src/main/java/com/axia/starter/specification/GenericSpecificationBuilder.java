package com.axia.starter.specification;

import com.axia.starter.enums.LogicalOperator;
import com.axia.starter.enums.SearchOperator;
import com.axia.starter.exceptions.SpecificationException;
import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.FilterRequest;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.util.CollectionUtils;

import java.util.List;

public class GenericSpecificationBuilder<E> {

    /**
     * Build Criteria from condition group (supports nested AND/OR)
     */
    public Criteria build(ConditionGroup conditionGroup) {
        if (conditionGroup == null || conditionGroup.isEmpty()) {
            return Criteria.empty();
        }
        return buildCriteriaFromGroup(conditionGroup);
    }

    /**
     * Build Criteria from simple filter list (backward compatible)
     */
    public Criteria build(List<FilterRequest> filters) {
        return build(filters, LogicalOperator.AND);
    }

    public Criteria build(List<FilterRequest> filters, LogicalOperator operator) {
        if (CollectionUtils.isEmpty(filters)) {
            return Criteria.empty();
        }
        ConditionGroup group = ConditionGroup.builder()
                .operator(operator)
                .conditions(filters)
                .build();
        return build(group);
    }

    private Criteria buildCriteriaFromGroup(ConditionGroup group) {
        Criteria result = Criteria.empty();
        LogicalOperator op = group.getOperator();
        int parts = 0;

        if (!CollectionUtils.isEmpty(group.getConditions())) {
            for (FilterRequest filter : group.getConditions()) {
                if (filter == null) continue;
                try {
                    Criteria c = createCriteria(filter);
                    if (c != null) {
                        result = combine(result, c, op);
                        parts++;
                    }
                } catch (Exception e) {
                    throw new SpecificationException("Failed to create criteria for field: " + filter.getField(), e);
                }
            }
        }

        if (!CollectionUtils.isEmpty(group.getGroups())) {
            for (ConditionGroup subGroup : group.getGroups()) {
                if (subGroup == null || subGroup.isEmpty()) continue;
                Criteria sub = buildCriteriaFromGroup(subGroup);
                result = combine(result, sub, op);
                parts++;
            }
        }

        // Un groupe ne doit JAMAIS être renvoyé comme simple chaîne dépliée :
        // "a OR b" collé à un parenthésage parent ("... AND c") rendrait
        // "a OR b AND c" (précédence SQL erronée => filtre ignoré). On force
        // donc un vrai groupe "(...)" dès qu'il y a plusieurs membres.
        return parts > 1 ? Criteria.empty().and(List.of(result)) : result;
    }

    private Criteria combine(Criteria base, Criteria next, LogicalOperator op) {
        if (base.isEmpty()) return next;
        return op == LogicalOperator.OR ? base.or(next) : base.and(next);
    }

    @SuppressWarnings("unchecked")
    private Criteria createCriteria(FilterRequest filter) {
        String field = getField(filter.getField());
        SearchOperator op = filter.getOperation();
        Object value = filter.getValue();
        Object secondValue = filter.getSecondValue();
        List<Object> values = filter.getValues();

        Criteria.CriteriaStep step = Criteria.where(field);

        return switch (op) {
            case EQUALS -> value == null ? step.isNull() : step.is(value);
            case NOT_EQUALS -> value == null ? step.isNotNull() : step.not(value);
            case LIKE -> value == null ? null
                    : step.like("%" + value.toString().toLowerCase() + "%").ignoreCase(true);
            case NOT_LIKE -> value == null ? null
                    : step.notLike("%" + value.toString().toLowerCase() + "%").ignoreCase(true);
            case GREATER_THAN -> value == null ? null : step.greaterThan(value);
            case GREATER_THAN_OR_EQUAL -> value == null ? null : step.greaterThanOrEquals(value);
            case LESS_THAN -> value == null ? null : step.lessThan(value);
            case LESS_THAN_OR_EQUAL -> value == null ? null : step.lessThanOrEquals(value);
            case IN -> CollectionUtils.isEmpty(values) ? null : step.in(values);
            case NOT_IN -> CollectionUtils.isEmpty(values) ? null : step.notIn(values);
            case IS_NULL -> step.isNull();
            case IS_NOT_NULL -> step.isNotNull();
            case BETWEEN -> (value == null || secondValue == null) ? null
                    : step.between(value, secondValue);
        };
    }

    /**
     * R2DBC Criteria ne gère pas les paths de relation ("address.city").
     * On ne supporte que les champs plats — colonne directe de l'entité.
     */
    private String getField(String field) {
        if (field == null || field.trim().isEmpty()) {
            throw new SpecificationException("Field name cannot be null or empty");
        }
        if (field.contains(".")) {
            throw new SpecificationException(
                    "Nested field paths are not supported with R2DBC Criteria: " + field
                            + ". Use a flat column or a custom @Query.");
        }
        return field;
    }
}