package com.axia.starter.request;

import com.axia.starter.enums.LogicalOperator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Nœud de l'arbre de filtres : des conditions et des sous-groupes, reliés par un
 * même opérateur.
 *
 * <p>L'opérateur s'applique conjointement aux {@link #conditions} et aux
 * {@link #groups} du niveau. Chaque sous-groupe est regroupé entre parenthèses
 * dans le SQL produit, ce qui préserve la priorité à tous les niveaux.
 *
 * <pre>{@code
 * { "operator": "and",
 *   "conditions": [ { "field": "status", "operation": "eq", "value": "ACTIVE" } ],
 *   "groups": [ { "operator": "or",
 *                 "conditions": [ { "field": "email", "operation": "endsWith",
 *                                   "value": "@axia.dev" } ] } ] }
 * }</pre>
 *
 * <p>Un groupe sans condition ni sous-groupe est ignoré, sans produire de
 * parenthèses vides.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConditionGroup {

    /**
     * Combinaison des conditions et sous-groupes de ce niveau.
     */
    @Builder.Default
    private LogicalOperator operator = LogicalOperator.AND;

    /**
     * Conditions appliquées directement à ce niveau.
     */
    @Valid
    @Size(max = 50)
    private List<FilterRequest> conditions;

    /**
     * Sous-groupes, mis entre parenthèses.
     */
    @Valid
    @Size(max = 20)
    private List<ConditionGroup> groups;

    /**
     * Un groupe sans condition ni sous-groupe est ignoré.
     *
     * @return {@code true} si ce groupe ne porte aucune condition
     */
    public boolean isEmpty() {
        return (conditions == null || conditions.isEmpty())
                && (groups == null || groups.isEmpty());
    }

    /**
     * Ajoute une condition, en initialisant la liste si besoin.
     *
     * @param condition condition à ajouter
     */
    public void addCondition(FilterRequest condition) {
        if (conditions == null) {
            conditions = new ArrayList<>();
        }
        conditions.add(condition);
    }

    /**
     * Ajoute un sous-groupe, en initialisant la liste si besoin.
     *
     * @param group groupe à ajouter
     */
    public void addGroup(ConditionGroup group) {
        if (groups == null) {
            groups = new ArrayList<>();
        }
        groups.add(group);
    }

    /**
     * Opération effective du groupe.
     *
     * @return l'opérateur du groupe, {@code AND} si aucun n'a été fourni
     */
    public LogicalOperator getOperator() {
        return operator == null ? LogicalOperator.AND : operator;
    }

    /**
     * Fabrique un groupe sans condition.
     *
     * @return un groupe vide, à remplir par l'appelant
     */
    public static ConditionGroup empty() {
        return ConditionGroup.builder().build();
    }
}
