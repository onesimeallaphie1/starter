package com.axia.starter.specification;

import com.axia.starter.enums.LogicalOperator;
import com.axia.starter.enums.SearchOperator;
import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.FilterRequest;
import org.junit.jupiter.api.Test;
import org.springframework.data.relational.core.query.Criteria;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verrouille le SQL produit par les groupes imbriqués.
 *
 * <p>Criteria.toString() passe par le renderer Spring Data : on vérifie donc
 * exactement la chaîne SQL qui partira vers la base, et pas seulement la
 * structure Java des Criteria.
 */
class CriteriaSqlTest {

    private final GenericSpecificationBuilder builder = new GenericSpecificationBuilder();

    @Test
    void rendersAFlatAndGroup() {
        assertEquals("(a = 1 AND (b = 2))", sql(ConditionGroup.builder()
                .conditions(List.of(eq("a", 1), eq("b", 2)))
                .build()));
    }

    @Test
    void rendersAFlatOrGroup() {
        assertEquals("(a = 1 OR (b = 2))", sql(ConditionGroup.builder()
                .operator(LogicalOperator.OR)
                .conditions(List.of(eq("a", 1), eq("b", 2)))
                .build()));
    }

    @Test
    void keepsAnOrGroupNestedInsideAnAndRoot() {
        assertEquals("(a = 1 AND ((b = 2 OR (c = 3))))", sql(ConditionGroup.builder()
                .operator(LogicalOperator.AND)
                .conditions(List.of(eq("a", 1)))
                .groups(List.of(or(eq("b", 2), eq("c", 3))))
                .build()));
    }

    @Test
    void keepsAnAndGroupNestedInsideAnOrRoot() {
        assertEquals("(a = 1 OR ((b = 2 AND (c = 3))))", sql(ConditionGroup.builder()
                .operator(LogicalOperator.OR)
                .conditions(List.of(eq("a", 1)))
                .groups(List.of(and(eq("b", 2), eq("c", 3))))
                .build()));
    }

    @Test
    void keepsBothSidesOfTwoNestedGroups() {
        assertEquals("((a = 1 OR (b = 2)) AND ((c = 3 OR (d = 4))))", sql(ConditionGroup.builder()
                .operator(LogicalOperator.AND)
                .groups(List.of(or(eq("a", 1), eq("b", 2)), or(eq("c", 3), eq("d", 4))))
                .build()));
    }

    @Test
    void keepsPrecedenceAcrossThreeLevels() {
        assertEquals("(a = 1 AND ((b = 2 OR ((c = 3 AND (d = 4))))))", sql(ConditionGroup.builder()
                .operator(LogicalOperator.AND)
                .conditions(List.of(eq("a", 1)))
                .groups(List.of(ConditionGroup.builder()
                        .operator(LogicalOperator.OR)
                        .conditions(List.of(eq("b", 2)))
                        .groups(List.of(and(eq("c", 3), eq("d", 4))))
                        .build()))
                .build()));
    }

    @Test
    void rendersTheGroupShapeProducedByTheControllerForSearchAndFilters() {
        ConditionGroup root = ConditionGroup.builder()
                .operator(LogicalOperator.AND)
                .groups(List.of(
                        ConditionGroup.builder()
                                .operator(LogicalOperator.OR)
                                .conditions(List.of(like("name", "ada"), like("email", "ada")))
                                .build(),
                        and(eq("status", "ACTIVE"))))
                .build();

        assertEquals("((name LIKE '%ada%' OR (email LIKE '%ada%')) AND (status = 'ACTIVE'))",
                sql(root));
    }

    /**
     * Une condition et un sous-groupe ne doivent jamais se retrouver au meme
     * niveau : sans l'englobement du groupe, le OR de la recherche "gagnerait" le
     * AND des filtres et la requete selectionnerait des lignes non filtrees.
     */
    @Test
    void doesNotLetASubGroupEscapeTheOperatorOfItsParent() {
        ConditionGroup root = ConditionGroup.builder()
                .operator(LogicalOperator.AND)
                .conditions(List.of(eq("name", "ada")))
                .groups(List.of(or(eq("email", "ada"), eq("city", "Paris"))))
                .build();

        assertEquals("(name = 'ada' AND ((email = 'ada' OR (city = 'Paris'))))", sql(root));
    }

    @Test
    void dropsEmptyGroupsInsteadOfEmittingEmptyParentheses() {
        assertEquals("a = 1", sql(ConditionGroup.builder()
                .conditions(List.of(eq("a", 1)))
                .groups(List.of(ConditionGroup.empty(), ConditionGroup.builder()
                        .conditions(List.of())
                        .groups(List.of())
                        .build(), ConditionGroup.empty()))
                .build()));
    }

    @Test
    void rendersEveryOperatorAgainstSql() {
        assertEquals("a = 1", sql(eq("a", 1)));
        assertEquals("a != 1", sql(cond("a", SearchOperator.NOT_EQUALS, 1)));
        assertEquals("a IS NULL", sql(cond("a", SearchOperator.EQUALS, null)));
        assertEquals("a IS NOT NULL", sql(cond("a", SearchOperator.NOT_EQUALS, null)));
        assertEquals("a IS NULL", sql(cond("a", SearchOperator.IS_NULL, null)));
        assertEquals("a IS NOT NULL", sql(cond("a", SearchOperator.IS_NOT_NULL, null)));
        assertEquals("a > 1", sql(cond("a", SearchOperator.GREATER_THAN, 1)));
        assertEquals("a >= 1", sql(cond("a", SearchOperator.GREATER_THAN_OR_EQUAL, 1)));
        assertEquals("a < 1", sql(cond("a", SearchOperator.LESS_THAN, 1)));
        assertEquals("a <= 1", sql(cond("a", SearchOperator.LESS_THAN_OR_EQUAL, 1)));
        assertEquals("a BETWEEN 1 AND 2", sql(ConditionGroup.builder()
                .conditions(List.of(FilterRequest.builder()
                        .field("a")
                        .operation(SearchOperator.BETWEEN)
                        .value(1)
                        .secondValue(2)
                        .build()))
                .build()));
    }

    /**
     * Le joker fourni par le client doit rester un caractère littéral. Le SQL
     * produit s'appuie sur la barre oblique inverse comme caractère d'échappement
     * par défaut de {@code LIKE} : voir {@code escapeLike}.
     */
    @Test
    void escapesWildcardsComingFromTheClient() {
        assertEquals("name LIKE '%100\\%%'", sql(like("name", "100%")));
        assertEquals("name LIKE '%a\\_b%'", sql(like("name", "a_b")));
        assertEquals("name LIKE '%back\\\\slash%'", sql(like("name", "back\\slash")));
    }

    @Test
    void escapesWildcardsOnTheOtherTextOperators() {
        assertEquals("name LIKE '50\\%%'", sql(cond("name", SearchOperator.STARTS_WITH, "50%")));
        assertEquals("name LIKE '%\\%'", sql(cond("name", SearchOperator.ENDS_WITH, "%")));
        assertEquals("name NOT LIKE '%a\\_b%'", sql(cond("name", SearchOperator.NOT_LIKE, "a_b")));
    }

    private String sql(ConditionGroup group) {
        return builder.build(group).toString();
    }

    private String sql(FilterRequest condition) {
        return sql(ConditionGroup.builder().conditions(List.of(condition)).build());
    }

    private ConditionGroup and(FilterRequest... conditions) {
        return ConditionGroup.builder()
                .operator(LogicalOperator.AND)
                .conditions(List.of(conditions))
                .build();
    }

    private ConditionGroup or(FilterRequest... conditions) {
        return ConditionGroup.builder()
                .operator(LogicalOperator.OR)
                .conditions(List.of(conditions))
                .build();
    }

    private FilterRequest eq(String field, Object value) {
        return cond(field, SearchOperator.EQUALS, value);
    }

    private FilterRequest like(String field, String value) {
        return cond(field, SearchOperator.LIKE, value);
    }

    private FilterRequest cond(String field, SearchOperator operation, Object value) {
        return FilterRequest.builder()
                .field(field)
                .operation(operation)
                .value(value)
                .build();
    }
}
