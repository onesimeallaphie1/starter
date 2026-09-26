package com.axia.starter.request;

import com.axia.starter.exceptions.InvalidSortException;
import com.axia.starter.exceptions.SpecificationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomPageRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void usesSafeDefaultsAndLegacySortWhenSortListIsEmpty() {
        CustomPageRequest request = CustomPageRequest.builder().build();
        Pageable pageable = request.toPageable();

        assertEquals(0, pageable.getPageNumber());
        assertEquals(20, pageable.getPageSize());
        assertEquals(List.of(new Sort.Order(Sort.Direction.ASC, "id")), pageable.getSort().toList());
    }

    @Test
    void appliesPageAndSizeBoundaries() {
        assertEquals(100, CustomPageRequest.builder().size(100).build().toPageable().getPageSize());
        assertEquals(0, CustomPageRequest.builder().page(0).build().toPageable().getPageNumber());
        assertThrows(SpecificationException.class,
                () -> CustomPageRequest.builder().page(-1).build().toPageable());
        assertThrows(SpecificationException.class,
                () -> CustomPageRequest.builder().size(0).build().toPageable());
        assertThrows(SpecificationException.class,
                () -> CustomPageRequest.builder().size(101).build().toPageable());
    }

    @Test
    void keepsMultipleSortOrders() {
        CustomPageRequest request = CustomPageRequest.builder()
                .sort(List.of(
                        sortRequest("name", Sort.Direction.DESC),
                        sortRequest("createdAt", Sort.Direction.ASC),
                        sortRequest("priority", Sort.Direction.DESC)))
                .build();

        Pageable pageable = request.toPageable(Set.of("name", "createdAt", "priority", "id"), "id");

        assertEquals(List.of(
                new Sort.Order(Sort.Direction.DESC, "name"),
                new Sort.Order(Sort.Direction.ASC, "createdAt"),
                new Sort.Order(Sort.Direction.DESC, "priority"),
                Sort.Order.asc("id")), pageable.getSort().toList());
    }

    @Test
    void enforcesMaximumNumberOfSortFields() {
        CustomPageRequest request = CustomPageRequest.builder()
                .sort(List.of(
                        sortRequest("a", Sort.Direction.ASC),
                        sortRequest("b", Sort.Direction.ASC),
                        sortRequest("c", Sort.Direction.ASC),
                        sortRequest("d", Sort.Direction.ASC)))
                .build();

        assertThrows(InvalidSortException.class, () -> request.toPageable(Set.of("a", "b", "c", "d"), "id"));
    }

    @Test
    void addsStableTieBreakerOnlyOnce() {
        CustomPageRequest withoutId = CustomPageRequest.builder()
                .sort(List.of(sortRequest("name", Sort.Direction.DESC)))
                .build();
        CustomPageRequest withId = CustomPageRequest.builder()
                .sort(List.of(sortRequest("name", Sort.Direction.DESC), sortRequest("id", Sort.Direction.DESC)))
                .build();

        assertEquals(List.of(
                new Sort.Order(Sort.Direction.DESC, "name"),
                Sort.Order.asc("id")),
                withoutId.toPageable(Set.of("name", "id"), "id").getSort().toList());
        assertEquals(List.of(
                new Sort.Order(Sort.Direction.DESC, "name"),
                new Sort.Order(Sort.Direction.DESC, "id")),
                withId.toPageable(Set.of("name", "id"), "id").getSort().toList());
    }

    @Test
    void doesNotAddStableFieldOutsideTheAllowList() {
        CustomPageRequest request = CustomPageRequest.builder()
                .sort(List.of(sortRequest("name", Sort.Direction.ASC)))
                .build();

        assertEquals(List.of(new Sort.Order(Sort.Direction.ASC, "name")),
                request.toPageable(Set.of("name"), "id").getSort().toList());
    }

    /**
     * Entité sans propriété {@code id} : le contrôleur renvoie alors
     * {@code getStableSortField() == null} et {@code id} sort de la liste blanche.
     * Aucun tri demandé ne doit pour autant être rejeté.
     */
    @Test
    void acceptsNoRequestedSortWhenThereIsNoStableField() {
        CustomPageRequest request = CustomPageRequest.builder().build();

        assertTrue(request.toPageable(Set.of("firstName", "lastName"), null).getSort().isUnsorted());
    }

    @Test
    void stillFallsBackToTheStableFieldWhenNoSortIsRequested() {
        CustomPageRequest request = CustomPageRequest.builder().build();

        assertEquals(List.of(Sort.Order.asc("id")),
                request.toPageable(Set.of("name", "id"), "id").getSort().toList());
    }

    @Test
    void rejectsSortFieldsOutsideTheAllowList() {
        CustomPageRequest request = CustomPageRequest.builder()
                .sort(List.of(sortRequest("secret", Sort.Direction.ASC)))
                .build();

        InvalidSortException exception = assertThrows(InvalidSortException.class,
                () -> request.toPageable(Set.of("id", "name"), "id"));

        assertTrue(exception.getMessage().contains("secret"));
    }

    @Test
    void trimsRequestedSortFields() {
        CustomPageRequest request = CustomPageRequest.builder()
                .sort(List.of(sortRequest("  name  ", Sort.Direction.ASC)))
                .build();

        assertEquals("name", request.toPageable(Set.of("name"), "id").getSort().getOrderFor("name").getProperty());
    }

    @Test
    void sortListTakesPrecedenceOverDeprecatedSortProperties() {
        CustomPageRequest request = CustomPageRequest.builder()
                .sortBy("legacy")
                .direction(Sort.Direction.DESC)
                .sort(List.of(sortRequest("name", Sort.Direction.ASC)))
                .build();

        assertEquals(List.of(new Sort.Order(Sort.Direction.ASC, "name"), Sort.Order.asc("id")),
                request.toPageable(Set.of("name", "id"), "id").getSort().toList());
    }

    @Test
    void rejectsBlankLegacySortWhenNoSortListExists() {
        CustomPageRequest request = CustomPageRequest.builder().sortBy(" ").build();

        assertThrows(InvalidSortException.class, () -> request.toPageable(Set.of("id"), "id"));
    }

    @Test
    void beanValidationReportsPageSortAndDirectionConstraints() {
        CustomPageRequest request = CustomPageRequest.builder()
                .page(-1)
                .size(0)
                .sort(List.of(
                        sortRequest("name", Sort.Direction.ASC),
                        sortRequest("createdAt", Sort.Direction.ASC),
                        sortRequest("priority", Sort.Direction.ASC),
                        sortRequest("id", Sort.Direction.ASC)))
                .direction(null)
                .build();

        var paths = validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .toList();

        assertTrue(paths.contains("page"));
        assertTrue(paths.contains("size"));
        assertTrue(paths.contains("sort"));
        assertTrue(paths.contains("direction"));
    }

    @Test
    void beanValidationRejectsNullSortAndInvalidNestedSort() {
        CustomPageRequest nullSort = CustomPageRequest.builder().sort(null).build();
        CustomPageRequest invalidSort = CustomPageRequest.builder()
                .sort(List.of(SortRequest.builder().field(" ").direction(null).build()))
                .build();

        assertEquals("sort", validator.validate(nullSort).iterator().next().getPropertyPath().toString());
        var nestedPaths = validator.validate(invalidSort).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .toList();
        assertTrue(nestedPaths.contains("sort[0].field"));
        assertTrue(nestedPaths.contains("sort[0].direction"));
    }

    @Test
    void acceptsNullSortDirectionAndUsesAsc() {
        CustomPageRequest request = CustomPageRequest.builder()
                .sort(List.of(SortRequest.builder().field("name").direction(null).build()))
                .build();

        assertEquals(List.of(new Sort.Order(Sort.Direction.ASC, "name"), Sort.Order.asc("id")),
                request.toPageable(Set.of("name", "id"), "id").getSort().toList());
    }

    @Test
    void rejectsBlankSortFieldFromRequestObject() {
        CustomPageRequest request = CustomPageRequest.builder()
                .sort(List.of(SortRequest.builder().field(" ").direction(Sort.Direction.ASC).build()))
                .build();

        assertThrows(InvalidSortException.class, () -> request.toPageable(Set.of("id"), "id"));
    }

    @Test
    void acceptsNullSortFieldFallsBackToEmptyStringAndIsRejected() {
        CustomPageRequest request = CustomPageRequest.builder()
                .sort(List.of(SortRequest.builder().field(null).direction(Sort.Direction.ASC).build()))
                .build();

        assertThrows(InvalidSortException.class, () -> request.toPageable(Set.of("id"), "id"));
    }

    @Test
    void legacySortPropertiesUseNullDirectionAsAsc() {
        CustomPageRequest request = CustomPageRequest.builder()
                .sortBy("name")
                .direction(null)
                .build();

        assertEquals(List.of(new Sort.Order(Sort.Direction.ASC, "name"), Sort.Order.asc("id")),
                request.toPageable(Set.of("name", "id"), "id").getSort().toList());
    }

    @Test
    void skipsBlankSortQueryParameters() {
        List<SortRequest> parsed = CustomPageRequest.parseSortParams(List.of("name,desc", "", "  ", "createdAt,asc"));

        assertEquals(2, parsed.size());
        assertEquals("name", parsed.get(0).getField());
        assertEquals("createdAt", parsed.get(1).getField());
    }

    @Test
    void parsesSpringStyleSortQueryParameters() {
        List<SortRequest> parsed = CustomPageRequest.parseSortParams(
                List.of("name,desc", "createdAt", "  priority , ASC "));

        assertEquals("name", parsed.get(0).getField());
        assertEquals(Sort.Direction.DESC, parsed.get(0).getDirection());
        assertEquals("createdAt", parsed.get(1).getField());
        assertEquals(Sort.Direction.ASC, parsed.get(1).getDirection());
        assertEquals("priority", parsed.get(2).getField());
        assertEquals(Sort.Direction.ASC, parsed.get(2).getDirection());
    }

    @Test
    void rejectsInvalidSortQueryParameters() {
        assertThrows(InvalidSortException.class,
                () -> CustomPageRequest.parseSortParams(List.of("name,sideways")));
        assertThrows(InvalidSortException.class,
                () -> CustomPageRequest.parseSortParams(List.of(",desc")));
    }

    @Test
    void usesPageableFactoryForStablePageMetadata() {
        Pageable pageable = CustomPageRequest.builder().page(2).size(3).build().toPageable();

        assertEquals(PageRequest.of(2, 3).getOffset(), pageable.getOffset());
        assertEquals(3, pageable.getPageSize());
    }

    private static SortRequest sortRequest(String field, Sort.Direction direction) {
        return SortRequest.builder().field(field).direction(direction).build();
    }
}
