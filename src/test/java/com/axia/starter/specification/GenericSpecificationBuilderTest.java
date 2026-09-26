package com.axia.starter.specification;

import com.axia.starter.enums.LogicalOperator;
import com.axia.starter.enums.SearchOperator;
import com.axia.starter.exceptions.SpecificationException;
import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.FilterRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.CriteriaDefinition;
import org.springframework.data.util.Pair;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GenericSpecificationBuilderTest {

    private final GenericSpecificationBuilder builder = new GenericSpecificationBuilder();

    @Test
    void returnsEmptyCriteriaForMissingInput() {
        assertTrue(builder.build((ConditionGroup) null).isEmpty());
        assertTrue(builder.build((List<FilterRequest>) null).isEmpty());
        assertTrue(builder.build(List.of()).isEmpty());
        assertTrue(builder.build(ConditionGroup.empty()).isEmpty());
    }

    @Test
    void combinesSimpleFiltersWithAndByDefault() {
        Criteria criteria = builder.build(List.of(
                filter("status", SearchOperator.EQUALS, "active"),
                filter("tenantId", SearchOperator.EQUALS, 7)));

        assertEquals("(status = 'active' AND (tenantId = 7))", criteria.toString());
    }

    @Test
    void combinesSimpleFiltersWithRequestedOrOperator() {
        Criteria criteria = builder.build(List.of(
                filter("status", SearchOperator.EQUALS, "active"),
                filter("status", SearchOperator.EQUALS, "pending")), LogicalOperator.OR);

        assertEquals("(status = 'active' OR (status = 'pending'))", criteria.toString());
    }

    @Test
    void nullListOperatorDefaultsToAnd() {
        Criteria criteria = builder.build(List.of(
                filter("first", SearchOperator.EQUALS, 1),
                filter("second", SearchOperator.EQUALS, 2)), null);

        assertEquals("(first = 1 AND (second = 2))", criteria.toString());
    }

    @Test
    void keepsNestedOrGroupInsideAndRoot() {
        ConditionGroup nestedOr = ConditionGroup.builder()
                .operator(LogicalOperator.OR)
                .conditions(List.of(
                        filter("b", SearchOperator.EQUALS, 2),
                        filter("c", SearchOperator.EQUALS, 3)))
                .build();
        ConditionGroup root = ConditionGroup.builder()
                .operator(LogicalOperator.AND)
                .conditions(List.of(
                        filter("a", SearchOperator.EQUALS, 1),
                        filter("d", SearchOperator.EQUALS, 4)))
                .groups(List.of(nestedOr))
                .build();

        Criteria criteria = builder.build(root);

        assertEquals("(a = 1 AND (d = 4) AND ((b = 2 OR (c = 3))))", criteria.toString());
    }

    @Test
    void keepsNestedAndGroupInsideOrRoot() {
        ConditionGroup nestedAnd = ConditionGroup.builder()
                .operator(LogicalOperator.AND)
                .conditions(List.of(
                        filter("c", SearchOperator.EQUALS, 3),
                        filter("d", SearchOperator.EQUALS, 4)))
                .build();
        ConditionGroup root = ConditionGroup.builder()
                .operator(LogicalOperator.OR)
                .conditions(List.of(
                        filter("a", SearchOperator.EQUALS, 1),
                        filter("b", SearchOperator.EQUALS, 2)))
                .groups(List.of(nestedAnd))
                .build();

        Criteria criteria = builder.build(root);

        assertEquals("(a = 1 OR (b = 2) OR ((c = 3 AND (d = 4))))", criteria.toString());
    }

    @Test
    void ignoresNullAndEmptyNestedGroups() {
        ConditionGroup root = ConditionGroup.builder()
                .operator(LogicalOperator.AND)
                .conditions(List.of(filter("a", SearchOperator.EQUALS, 1)))
                .groups(Arrays.asList(null, ConditionGroup.empty(),
                        ConditionGroup.builder()
                                .conditions(List.of(filter("b", SearchOperator.EQUALS, 2)))
                                .build()))
                .build();

        assertEquals("(a = 1 AND (b = 2))", builder.build(root).toString());
    }

    @Test
    void trimsAndAcceptsSimpleFieldNames() {
        Criteria criteria = builder.build(List.of(filter("  user_name  ", SearchOperator.EQUALS, "Ada")));

        assertEquals("user_name", criteria.getColumn().getReference());
    }

    @ParameterizedTest
    @MethodSource("validOperators")
    void mapsEverySupportedOperator(FilterRequest request,
                                    CriteriaDefinition.Comparator comparator,
                                    Object expectedValue) {
        Criteria criteria = builder.build(List.of(request));

        assertEquals("value", criteria.getColumn().getReference());
        assertEquals(comparator, criteria.getComparator());
        assertEquals(expectedValue, criteria.getValue());
    }

    private static Stream<Arguments> validOperators() {
        return Stream.of(
                Arguments.of(filter("value", SearchOperator.EQUALS, "same"), CriteriaDefinition.Comparator.EQ, "same"),
                Arguments.of(filter("value", SearchOperator.EQUALS, null), CriteriaDefinition.Comparator.IS_NULL, null),
                Arguments.of(filter("value", SearchOperator.NOT_EQUALS, "other"), CriteriaDefinition.Comparator.NEQ, "other"),
                Arguments.of(filter("value", SearchOperator.NOT_EQUALS, null), CriteriaDefinition.Comparator.IS_NOT_NULL, null),
                Arguments.of(filter("value", SearchOperator.LIKE, "text"), CriteriaDefinition.Comparator.LIKE, "%text%"),
                Arguments.of(filter("value", SearchOperator.STARTS_WITH, "text"), CriteriaDefinition.Comparator.LIKE, "text%"),
                Arguments.of(filter("value", SearchOperator.ENDS_WITH, "text"), CriteriaDefinition.Comparator.LIKE, "%text"),
                Arguments.of(filter("value", SearchOperator.NOT_LIKE, "text"), CriteriaDefinition.Comparator.NOT_LIKE, "%text%"),
                Arguments.of(filter("value", SearchOperator.GREATER_THAN, 4), CriteriaDefinition.Comparator.GT, 4),
                Arguments.of(filter("value", SearchOperator.GREATER_THAN_OR_EQUAL, 4), CriteriaDefinition.Comparator.GTE, 4),
                Arguments.of(filter("value", SearchOperator.LESS_THAN, 4), CriteriaDefinition.Comparator.LT, 4),
                Arguments.of(filter("value", SearchOperator.LESS_THAN_OR_EQUAL, 4), CriteriaDefinition.Comparator.LTE, 4),
                Arguments.of(FilterRequest.builder().field("value").operation(SearchOperator.IN)
                        .values(List.of(1, 2)).build(), CriteriaDefinition.Comparator.IN, List.of(1, 2)),
                Arguments.of(FilterRequest.builder().field("value").operation(SearchOperator.NOT_IN)
                        .values(List.of(1, 2)).build(), CriteriaDefinition.Comparator.NOT_IN, List.of(1, 2)),
                Arguments.of(filter("value", SearchOperator.IS_NULL, null), CriteriaDefinition.Comparator.IS_NULL, null),
                Arguments.of(filter("value", SearchOperator.IS_NOT_NULL, null), CriteriaDefinition.Comparator.IS_NOT_NULL, null),
                Arguments.of(FilterRequest.builder().field("value").operation(SearchOperator.BETWEEN)
                        .value(1).secondValue(3).build(), CriteriaDefinition.Comparator.BETWEEN, Pair.of(1, 3)));
    }

    @Test
    void appliesIgnoreCaseAndEscapesLikeMetacharacters() {
        Criteria like = builder.build(List.of(filter("value", SearchOperator.LIKE, "50%_\\off")));
        Criteria startsWith = builder.build(List.of(filter("value", SearchOperator.STARTS_WITH, "50%_\\off")));
        Criteria endsWith = builder.build(List.of(filter("value", SearchOperator.ENDS_WITH, "50%_\\off")));
        Criteria notLike = builder.build(List.of(filter("value", SearchOperator.NOT_LIKE, "50%_\\off")));

        assertEquals("%50\\%\\_\\\\off%", like.getValue());
        assertEquals("50\\%\\_\\\\off%", startsWith.getValue());
        assertEquals("%50\\%\\_\\\\off", endsWith.getValue());
        assertEquals("%50\\%\\_\\\\off%", notLike.getValue());
        assertTrue(like.isIgnoreCase());
        assertTrue(startsWith.isIgnoreCase());
        assertTrue(endsWith.isIgnoreCase());
        assertTrue(notLike.isIgnoreCase());
    }

    @ParameterizedTest
    @MethodSource("invalidFilters")
    void rejectsInvalidFilters(FilterRequest request, String messagePart) {
        SpecificationException exception = assertThrows(SpecificationException.class,
                () -> builder.build(Collections.singletonList(request)));

        assertTrue(exception.getMessage().contains(messagePart));
    }

    private static Stream<Arguments> invalidFilters() {
        FilterRequest missingOperation = FilterRequest.builder().field("value").build();
        FilterRequest missingLikeValue = filter("value", SearchOperator.LIKE, null);
        FilterRequest nonTextLike = filter("value", SearchOperator.LIKE, 12);
        FilterRequest blankLike = filter("value", SearchOperator.LIKE, "  ");
        FilterRequest missingStartsValue = filter("value", SearchOperator.STARTS_WITH, null);
        FilterRequest missingEndsValue = filter("value", SearchOperator.ENDS_WITH, null);
        FilterRequest missingNotLikeValue = filter("value", SearchOperator.NOT_LIKE, null);
        FilterRequest missingGreaterValue = filter("value", SearchOperator.GREATER_THAN, null);
        FilterRequest missingGreaterOrEqualValue = filter("value", SearchOperator.GREATER_THAN_OR_EQUAL, null);
        FilterRequest missingLessValue = filter("value", SearchOperator.LESS_THAN, null);
        FilterRequest missingLessOrEqualValue = filter("value", SearchOperator.LESS_THAN_OR_EQUAL, null);
        FilterRequest emptyIn = FilterRequest.builder().field("value").operation(SearchOperator.IN)
                .values(List.of()).build();
        FilterRequest nullInValue = FilterRequest.builder().field("value").operation(SearchOperator.IN)
                .values(Arrays.asList(1, null)).build();
        FilterRequest emptyNotIn = FilterRequest.builder().field("value").operation(SearchOperator.NOT_IN)
                .values(List.of()).build();
        FilterRequest nullNotInValue = FilterRequest.builder().field("value").operation(SearchOperator.NOT_IN)
                .values(Arrays.asList(null, 2)).build();
        FilterRequest missingBetweenStart = FilterRequest.builder().field("value").operation(SearchOperator.BETWEEN)
                .secondValue(3).build();
        FilterRequest missingBetweenEnd = FilterRequest.builder().field("value").operation(SearchOperator.BETWEEN)
                .value(1).build();
        return Stream.of(
                Arguments.of(null, "ne peut pas être null"),
                Arguments.of(missingOperation, "opérateur de filtre ne peut pas être null"),
                Arguments.of(FilterRequest.builder().field(null).operation(SearchOperator.EQUALS).value(1).build(),
                        "nom du champ ne peut pas être vide"),
                Arguments.of(FilterRequest.builder().field(" ").operation(SearchOperator.EQUALS).value(1).build(),
                        "nom du champ ne peut pas être vide"),
                Arguments.of(FilterRequest.builder().field("user.name").operation(SearchOperator.EQUALS).value(1).build(),
                        "Nom de champ invalide"),
                Arguments.of(FilterRequest.builder().field("1name").operation(SearchOperator.EQUALS).value(1).build(),
                        "Nom de champ invalide"),
                Arguments.of(missingLikeValue, "LIKE requiert une valeur"),
                Arguments.of(nonTextLike, "LIKE requiert une valeur texte"),
                Arguments.of(blankLike, "LIKE requiert une valeur non vide"),
                Arguments.of(missingStartsValue, "STARTS_WITH requiert une valeur"),
                Arguments.of(missingEndsValue, "ENDS_WITH requiert une valeur"),
                Arguments.of(missingNotLikeValue, "NOT_LIKE requiert une valeur"),
                Arguments.of(missingGreaterValue, "GREATER_THAN requiert une valeur"),
                Arguments.of(missingGreaterOrEqualValue, "GREATER_THAN_OR_EQUAL requiert une valeur"),
                Arguments.of(missingLessValue, "LESS_THAN requiert une valeur"),
                Arguments.of(missingLessOrEqualValue, "LESS_THAN_OR_EQUAL requiert une valeur"),
                Arguments.of(emptyIn, "IN requiert une liste values non vide"),
                Arguments.of(nullInValue, "IN ne peut pas contenir de valeur null"),
                Arguments.of(emptyNotIn, "NOT_IN requiert une liste values non vide"),
                Arguments.of(nullNotInValue, "NOT_IN ne peut pas contenir de valeur null"),
                Arguments.of(missingBetweenStart, "BETWEEN requiert une valeur"),
                Arguments.of(missingBetweenEnd, "between requiert value et secondValue"));
    }

    @Test
    void acceptsInValuesProvidedAsValueArrayAndBetweenRangeAsValues() {
        Criteria in = builder.build(List.of(FilterRequest.builder()
                .field("status")
                .operation(SearchOperator.IN)
                .value(List.of("a", "b"))
                .build()));
        Criteria between = builder.build(List.of(FilterRequest.builder()
                .field("age")
                .operation(SearchOperator.BETWEEN)
                .values(List.of(18, 30))
                .build()));

        assertEquals(CriteriaDefinition.Comparator.IN, in.getComparator());
        assertEquals(List.of("a", "b"), in.getValue());
        assertEquals(CriteriaDefinition.Comparator.BETWEEN, between.getComparator());
        assertEquals(Pair.of(18, 30), between.getValue());
    }

    @Test
    void doesNotCreateCriteriaForUnknownState() {
        Criteria criteria = builder.build(List.of(filter("value", SearchOperator.EQUALS, "ok")));

        assertFalse(criteria.isEmpty());
        assertEquals("value = 'ok'", criteria.toString());
    }

    private static FilterRequest filter(String field, SearchOperator operation, Object value) {
        return FilterRequest.builder()
                .field(field)
                .operation(operation)
                .value(value)
                .build();
    }
}
