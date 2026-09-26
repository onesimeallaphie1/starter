package com.axia.starter.specification;

import com.axia.starter.enums.LogicalOperator;
import com.axia.starter.request.ConditionGroup;
import org.junit.jupiter.api.Test;
import org.springframework.data.relational.core.query.Criteria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SpecificationBuilderTest {

    @Test
    void buildsNestedGroupsAndReturnsToParent() {
        SpecificationBuilder<Object> builder = SpecificationBuilder.create();
        SpecificationBuilder.GroupBuilder<Object> root = builder.and();

        root.eq("a", 1)
                .orGroup()
                .eq("b", 2)
                .eq("c", 3)
                .end()
                .eq("d", 4);

        Criteria criteria = builder.build();

        assertEquals("(a = 1 AND (d = 4) AND ((b = 2 OR (c = 3))))", criteria.toString());
    }

    @Test
    void buildsAnOrRootWithAndNestedGroup() {
        SpecificationBuilder<Object> builder = SpecificationBuilder.create();
        SpecificationBuilder.GroupBuilder<Object> root = builder.or();

        root.eq("a", 1)
                .andGroup()
                .eq("b", 2)
                .eq("c", 3)
                .end()
                .eq("d", 4);

        assertEquals("(a = 1 OR (d = 4) OR ((b = 2 AND (c = 3))))", builder.build().toString());
    }

    @Test
    void exposesCollectionAndVarargsMembershipHelpers() {
        SpecificationBuilder<Object> builder = SpecificationBuilder.create();
        SpecificationBuilder.GroupBuilder<Object> root = builder.and();

        root.in("status", "active", "pending")
                .notIn("role", java.util.List.of("blocked"));

        assertEquals("(status IN ('active', 'pending') AND (role NOT IN ('blocked')))",
                builder.build().toString());
    }

    @Test
    void rejectsEndingTheRootGroup() {
        SpecificationBuilder.GroupBuilder<Object> root = SpecificationBuilder.<Object>create().and();

        assertThrows(IllegalStateException.class, root::end);
    }

    @Test
    void usesTheProvidedCriteriaBuilder() {
        GenericSpecificationBuilder criteriaBuilder = new GenericSpecificationBuilder();
        SpecificationBuilder<Object> builder = SpecificationBuilder.create(criteriaBuilder);
        SpecificationBuilder.GroupBuilder<Object> root = builder.and();
        root.eq("active", true);

        assertEquals("active = 'true'", builder.build().toString());
    }

    @Test
    void nullCriteriaBuilderIsRejected() {
        assertThrows(NullPointerException.class, () -> SpecificationBuilder.create(null));
    }

    @Test
    void mapsEveryEqualityOperator() {
        SpecificationBuilder<Object> builder = SpecificationBuilder.create();
        SpecificationBuilder.GroupBuilder<Object> root = builder.and();

        root.eq("a", 1)
                .ne("b", 2);

        assertEquals("(a = 1 AND (b != 2))", builder.build().toString());
    }

    @Test
    void mapsLikeOperatorsWithWildcardWrapping() {
        SpecificationBuilder<Object> builder = SpecificationBuilder.create();
        SpecificationBuilder.GroupBuilder<Object> root = builder.and();

        root.like("name", "Ada")
                .contains("email", "example")
                .startsWith("code", "ABC")
                .endsWith("code", "XYZ")
                .notLike("bio", "spam");

        Criteria criteria = builder.build();
        String rendered = criteria.toString();

        assertEquals("(name LIKE '%Ada%' AND (email LIKE '%example%') AND (code LIKE 'ABC%') AND (code LIKE '%XYZ') AND (bio NOT LIKE '%spam%'))",
                rendered);
    }

    @Test
    void mapsComparisonOperators() {
        SpecificationBuilder<Object> builder = SpecificationBuilder.create();
        SpecificationBuilder.GroupBuilder<Object> root = builder.and();

        root.gt("age", 18)
                .gte("score", 100)
                .lt("rank", 5)
                .lte("rank", 5);

        assertEquals("(age > 18 AND (score >= 100) AND (rank < 5) AND (rank <= 5))",
                builder.build().toString());
    }

    @Test
    void mapsBetweenAndMembershipOperators() {
        SpecificationBuilder<Object> builder = SpecificationBuilder.create();
        SpecificationBuilder.GroupBuilder<Object> root = builder.and();

        root.between("age", 18, 30)
                .in("status", java.util.List.of("active", "pending"))
                .notIn("role", java.util.List.of("blocked"));

        Criteria criteria = builder.build();
        String rendered = criteria.toString();

        assertEquals("(age BETWEEN 18 AND 30 AND (status IN ('active', 'pending')) AND (role NOT IN ('blocked')))",
                rendered);
    }

    @Test
    void mapsNullChecks() {
        SpecificationBuilder<Object> builder = SpecificationBuilder.create();
        SpecificationBuilder.GroupBuilder<Object> root = builder.and();

        root.isNull("deletedAt")
                .isNotNull("createdAt");

        assertEquals("(deletedAt IS NULL AND (createdAt IS NOT NULL))", builder.build().toString());
    }

    @Test
    void buildsMultipleNestedGroupsAndReturnsToParent() {
        SpecificationBuilder<Object> builder = SpecificationBuilder.create();
        SpecificationBuilder.GroupBuilder<Object> root = builder.and();

        root.eq("a", 1)
                .andGroup()
                .eq("b", 2)
                .orGroup()
                .eq("c", 3)
                .eq("d", 4)
                .end()
                .end()
                .eq("e", 5);

        Criteria criteria = builder.build();

        assertEquals("(a = 1 AND (e = 5) AND ((b = 2 AND ((c = 3 OR (d = 4))))))",
                criteria.toString());
    }

    @Test
    void buildsFromGroupBuilder() {
        SpecificationBuilder<Object> builder = SpecificationBuilder.create();
        SpecificationBuilder.GroupBuilder<Object> root = builder.and();
        root.eq("active", true).eq("verified", true);

        Criteria criteria = root.build();

        assertEquals("(active = 'true' AND (verified = 'true'))", criteria.toString());
        // root.build() must also work through the parent
        assertEquals("(active = 'true' AND (verified = 'true'))", builder.build().toString());
    }

    @Test
    void orRootWithNestedOrGroup() {
        SpecificationBuilder<Object> builder = SpecificationBuilder.create();
        SpecificationBuilder.GroupBuilder<Object> root = builder.or();

        root.eq("a", 1)
                .orGroup()
                .eq("b", 2)
                .eq("c", 3)
                .end()
                .eq("d", 4);

        assertEquals("(a = 1 OR (d = 4) OR ((b = 2 OR (c = 3))))", builder.build().toString());
    }
}