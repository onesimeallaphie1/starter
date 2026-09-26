package com.axia.starter.request;

import com.axia.starter.enums.SearchOperator;
import com.axia.starter.exceptions.InvalidFilterException;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FilterPolicyTest {

    @Test
    void acceptsAllowedFieldsAndOperators() {
        FilterPolicy policy = FilterPolicy.builder("name", "status")
                .allowedOperators(SearchOperator.EQUALS, SearchOperator.LIKE)
                .build();
        ConditionGroup group = ConditionGroup.builder()
                .conditions(List.of(
                        condition(" name ", SearchOperator.EQUALS, "Ada"),
                        condition("status", SearchOperator.LIKE, "active")))
                .build();

        assertDoesNotThrow(() -> policy.validate(group));
        assertEquals(Set.of("name", "status"), policy.getAllowedFields());
        assertEquals(Set.of(SearchOperator.EQUALS, SearchOperator.LIKE), policy.getAllowedOperators());
    }

    @Test
    void rejectsUnallowedFieldAndOperator() {
        FilterPolicy policy = FilterPolicy.builder("name")
                .allowedOperators(SearchOperator.EQUALS)
                .build();

        InvalidFilterException fieldException = assertThrows(InvalidFilterException.class,
                () -> policy.validate(groupWith(condition("other", SearchOperator.EQUALS, "value"))));
        InvalidFilterException operatorException = assertThrows(InvalidFilterException.class,
                () -> policy.validate(groupWith(condition("name", SearchOperator.LIKE, "value"))));

        assertTrue(fieldException.getMessage().contains("other"));
        assertTrue(operatorException.getMessage().contains("name"));
    }

    @Test
    void rejectsMissingFieldsRelationsAndNullConditions() {
        FilterPolicy policy = FilterPolicy.builder("name").build();

        assertThrows(InvalidFilterException.class,
                () -> policy.validate(groupWith(condition(null, SearchOperator.EQUALS, "value"))));
        assertThrows(InvalidFilterException.class,
                () -> policy.validate(groupWith(condition("  ", SearchOperator.EQUALS, "value"))));
        assertThrows(InvalidFilterException.class,
                () -> policy.validate(groupWith(condition("profile.name", SearchOperator.EQUALS, "value"))));
        assertThrows(InvalidFilterException.class,
                () -> policy.validate(groupWith((FilterRequest) null)));
        assertThrows(InvalidFilterException.class,
                () -> policy.validate(ConditionGroup.builder().groups(Arrays.asList((ConditionGroup) null)).build()));
    }

    @Test
    void validatesConditionCountAtTheBoundary() {
        FilterPolicy policy = FilterPolicy.builder("name").maxConditions(2).build();
        ConditionGroup twoConditions = groupWith(
                condition("name", SearchOperator.EQUALS, "one"),
                condition("name", SearchOperator.EQUALS, "two"));
        ConditionGroup threeConditions = groupWith(
                condition("name", SearchOperator.EQUALS, "one"),
                condition("name", SearchOperator.EQUALS, "two"),
                condition("name", SearchOperator.EQUALS, "three"));

        assertDoesNotThrow(() -> policy.validate(twoConditions));
        InvalidFilterException exception = assertThrows(InvalidFilterException.class,
                () -> policy.validate(threeConditions));
        assertTrue(exception.getMessage().contains("2"));
    }

    @Test
    void validatesNestedGroupCount() {
        ConditionGroup child = groupWith(condition("name", SearchOperator.EQUALS, "child"));
        ConditionGroup root = ConditionGroup.builder().groups(List.of(child)).build();

        assertDoesNotThrow(() -> FilterPolicy.builder("name").maxGroups(2).build().validate(root));
        assertThrows(InvalidFilterException.class,
                () -> FilterPolicy.builder("name").maxGroups(1).build().validate(root));
    }

    @Test
    void validatesMaximumDepth() {
        ConditionGroup grandChild = groupWith(condition("name", SearchOperator.EQUALS, "grandchild"));
        ConditionGroup child = ConditionGroup.builder().groups(List.of(grandChild)).build();
        ConditionGroup root = ConditionGroup.builder().groups(List.of(child)).build();

        assertDoesNotThrow(() -> FilterPolicy.builder("name").maxDepth(3).build().validate(root));
        InvalidFilterException exception = assertThrows(InvalidFilterException.class,
                () -> FilterPolicy.builder("name").maxDepth(2).build().validate(root));
        assertTrue(exception.getMessage().contains("2"));
    }

    @Test
    void validatesValuesCount() {
        FilterPolicy policy = FilterPolicy.builder("status").maxValues(2).build();
        FilterRequest twoValues = FilterRequest.builder()
                .field("status")
                .operation(SearchOperator.IN)
                .values(List.of("a", "b"))
                .build();
        FilterRequest threeValues = FilterRequest.builder()
                .field("status")
                .operation(SearchOperator.IN)
                .values(List.of("a", "b", "c"))
                .build();

        assertDoesNotThrow(() -> policy.validate(groupWith(twoValues)));
        assertThrows(InvalidFilterException.class, () -> policy.validate(groupWith(threeValues)));
    }

    @Test
    void nullGroupIsIgnoredByPolicy() {
        assertDoesNotThrow(() -> FilterPolicy.builder("name").build().validate(null));
    }

    @Test
    void allowedFieldAndOperatorCollectionsAreImmutableSnapshots() {
        FilterPolicy policy = FilterPolicy.builder(List.of("name")).build();

        assertThrows(UnsupportedOperationException.class, () -> policy.getAllowedFields().add("other"));
        assertThrows(UnsupportedOperationException.class, () -> policy.getAllowedOperators().clear());
    }

    @Test
    void rejectsNonPositiveLimits() {
        assertThrows(IllegalArgumentException.class, () -> FilterPolicy.builder("name").maxConditions(0).build());
        assertThrows(IllegalArgumentException.class, () -> FilterPolicy.builder("name").maxGroups(0).build());
        assertThrows(IllegalArgumentException.class, () -> FilterPolicy.builder("name").maxDepth(0).build());
        assertThrows(IllegalArgumentException.class, () -> FilterPolicy.builder("name").maxValues(0).build());
    }

    @Test
    void builderAcceptsVarargsFields() {
        FilterPolicy policy = FilterPolicy.builder("a", "b", "c").build();

        assertEquals(Set.of("a", "b", "c"), policy.getAllowedFields());
    }

    @Test
    void builderAcceptsFieldCollection() {
        FilterPolicy policy = FilterPolicy.builder(List.of("x", "y")).build();

        assertEquals(Set.of("x", "y"), policy.getAllowedFields());
    }

    @Test
    void builderAcceptsOperatorCollection() {
        FilterPolicy policy = FilterPolicy.builder("name")
                .allowedOperators(List.of(SearchOperator.EQUALS, SearchOperator.LIKE))
                .build();

        assertEquals(Set.of(SearchOperator.EQUALS, SearchOperator.LIKE), policy.getAllowedOperators());
    }

    @Test
    void builderAcceptsNullFieldCollection() {
        FilterPolicy policy = FilterPolicy.builder((Collection<String>) null).build();

        assertTrue(policy.getAllowedFields().isEmpty());
    }

    private static ConditionGroup groupWith(FilterRequest... conditions) {
        return ConditionGroup.builder().conditions(Arrays.asList(conditions)).build();
    }

    private static FilterRequest condition(String field, SearchOperator operation, Object value) {
        return FilterRequest.builder().field(field).operation(operation).value(value).build();
    }
}
