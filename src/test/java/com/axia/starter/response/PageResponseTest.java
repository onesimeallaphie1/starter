package com.axia.starter.response;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageResponseTest {

    @Test
    void mapsPageMetadataContentAndSort() {
        Page<String> page = new PageImpl<>(
                List.of("one", "two"),
                PageRequest.of(1, 2, Sort.by(
                        new Sort.Order(Sort.Direction.DESC, "name"),
                        new Sort.Order(Sort.Direction.ASC, "id"))),
                5);

        PageResponse<String> response = PageResponse.from(page);

        assertEquals(List.of("one", "two"), response.content());
        assertEquals(1, response.page());
        assertEquals(2, response.size());
        assertEquals(5, response.totalElements());
        assertEquals(3, response.totalPages());
        assertFalse(response.first());
        assertFalse(response.last());
        assertEquals(List.of(
                new PageResponse.SortItem("name", Sort.Direction.DESC),
                new PageResponse.SortItem("id", Sort.Direction.ASC)), response.sort());
    }

    @Test
    void mapsAnEmptyFirstAndLastPage() {
        PageResponse<String> response = PageResponse.from(
                new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertTrue(response.content().isEmpty());
        assertEquals(0, response.totalElements());
        assertEquals(0, response.totalPages());
        assertTrue(response.first());
        assertTrue(response.last());
        assertTrue(response.sort().isEmpty());
    }

    @Test
    void copiesContentAndSortDefensively() {
        List<String> content = new ArrayList<>(List.of("value"));
        List<PageResponse.SortItem> sort = new ArrayList<>(List.of(
                new PageResponse.SortItem("id", Sort.Direction.ASC)));
        PageResponse<String> response = new PageResponse<>(content, 0, 10, 1, 1, true, true, sort);

        content.clear();
        sort.clear();

        assertEquals(List.of("value"), response.content());
        assertEquals(1, response.sort().size());
        assertThrows(UnsupportedOperationException.class, () -> response.content().add("other"));
        assertThrows(UnsupportedOperationException.class, () -> response.sort().clear());
    }
}
