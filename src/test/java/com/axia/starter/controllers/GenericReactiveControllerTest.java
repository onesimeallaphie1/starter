package com.axia.starter.controllers;

import com.axia.starter.enums.LogicalOperator;
import com.axia.starter.enums.SearchOperator;
import com.axia.starter.errors.GenericErrorHandler;
import com.axia.starter.exceptions.InvalidFilterException;
import com.axia.starter.exceptions.ResourceNotFoundException;
import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.FilterRequest;
import com.axia.starter.request.ResourceQuery;
import com.axia.starter.response.PageResponse;
import com.axia.starter.service.IService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.bind.annotation.RequestMapping;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GenericReactiveControllerTest {

    @Mock
    private IService<Object, ItemDto, Long> service;

    private TestController controller;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        controller = new TestController(service, List.of("name", "email"));
        client = WebTestClient.bindToController(controller)
                .controllerAdvice(new GenericErrorHandler())
                .build();
    }

    @Test
    void combinesSearchAndFiltersWithAnd() {
        ConditionGroup group = controller.prepareConditionGroup(ResourceQuery.builder()
                .query(" ada ")
                .filters(ConditionGroup.builder()
                        .conditions(List.of(FilterRequest.builder()
                                .field("name")
                                .operation(SearchOperator.EQUALS)
                                .value("Ada")
                                .build()))
                        .build())
                .build());

        assertEquals(LogicalOperator.AND, group.getOperator());
        assertEquals(2, group.getGroups().size());
        ConditionGroup search = group.getGroups().get(0);
        assertEquals(LogicalOperator.OR, search.getOperator());
        assertEquals(2, search.getConditions().size());
        assertEquals(SearchOperator.LIKE, search.getConditions().get(0).getOperation());
        assertEquals("ada", search.getConditions().get(0).getValue());
        assertEquals("name", group.getGroups().get(1).getConditions().get(0).getField());
    }

    @Test
    void rejectsSearchWhenNoSearchFieldIsConfigured() {
        TestController withoutSearch = new TestController(service, List.of());

        assertThrows(InvalidFilterException.class,
                () -> withoutSearch.prepareConditionGroup(ResourceQuery.builder().query("ada").build()));
    }

    @Test
    void paginatesOverGetQueryParameters() {
        when(service.paginate(any(ConditionGroup.class), any(Pageable.class)))
                .thenReturn(Mono.just(new PageImpl<>(
                        List.of(new ItemDto(1L, "Ada")),
                        org.springframework.data.domain.PageRequest.of(0, 20),
                        1)));

        client.get()
                .uri("/items?query=Ada&page=0&size=20&sort=name,desc")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[0].name").isEqualTo("Ada")
                .jsonPath("$.totalElements").isEqualTo(1);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        ArgumentCaptor<ConditionGroup> conditions = ArgumentCaptor.forClass(ConditionGroup.class);
        verify(service).paginate(conditions.capture(), pageable.capture());
        assertEquals("name", pageable.getValue().getSort().getOrderFor("name").getProperty());
        assertEquals("id", pageable.getValue().getSort().getOrderFor("id").getProperty());
        assertEquals("Ada", conditions.getValue().getGroups().get(0).getConditions().get(0).getValue());
    }

    @Test
    void rejectsUnknownFilterFields() {
        client.post()
                .uri("/items/paginate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"filters":{"conditions":[{"field":"secret","operation":"eq","value":"x"}]}}
                        """)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isEqualTo("INVALID_QUERY");
    }

    @Test
    void listsUntilTheConfiguredCap() {
        controller.maxListSize = 1;
        when(service.list(any(ConditionGroup.class), any(Sort.class)))
                .thenReturn(Flux.just(new ItemDto(1L, "Ada"), new ItemDto(2L, "Grace")));

        client.post()
                .uri("/items/list")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isEqualTo(400)
                .expectBody()
                .jsonPath("$.code").isEqualTo("LIST_LIMIT_EXCEEDED");
    }

    @Test
    void appliesAStableSortToList() {
        when(service.list(any(ConditionGroup.class), any(Sort.class)))
                .thenReturn(Flux.just(new ItemDto(1L, "Ada")));

        client.post()
                .uri("/items/list")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"pagination\":{\"sort\":[{\"field\":\"name\",\"direction\":\"DESC\"}]}}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].name").isEqualTo("Ada");

        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(service).list(any(ConditionGroup.class), sort.capture());
        assertEquals(Sort.Direction.DESC, sort.getValue().getOrderFor("name").getDirection());
        assertEquals("id", sort.getValue().getOrderFor("id").getProperty());
    }

    @Test
    void createsAResource() {
        when(service.create(any(ItemDto.class))).thenReturn(Mono.just(new ItemDto(1L, "Ada")));

        client.post()
                .uri("/items")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":null,\"name\":\"Ada\"}")
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.name").isEqualTo("Ada");
    }

    @Test
    void updatesAResource() {
        when(service.update(eq(1L), any(ItemDto.class))).thenReturn(Mono.just(new ItemDto(1L, "Grace")));

        client.put()
                .uri("/items/1")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"id\":null,\"name\":\"Grace\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.name").isEqualTo("Grace");
    }

    @Test
    void deletesAResource() {
        when(service.delete(1L)).thenReturn(Mono.empty());

        client.delete()
                .uri("/items/1")
                .exchange()
                .expectStatus().isNoContent()
                .expectBody().isEmpty();
    }

    @Test
    void readsAResource() {
        when(service.findById(1L)).thenReturn(Mono.just(new ItemDto(1L, "Ada")));

        client.get()
                .uri("/items/1")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(1);
    }

    @Test
    void mapsAMissingResourceToNotFound() {
        when(service.findById(99L))
                .thenReturn(Mono.error(new ResourceNotFoundException("Ressource introuvable")));

        client.get()
                .uri("/items/99")
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.code").isEqualTo("RESOURCE_NOT_FOUND");
    }

    @Test
    void servesTheExportAsADownloadableWorkbook() {
        when(service.export(any(ConditionGroup.class), any(Sort.class)))
                .thenReturn(Mono.just(new byte[]{1, 2, 3}));

        client.post()
                .uri("/items/export")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .expectHeader().value(HttpHeaders.CONTENT_DISPOSITION, value ->
                        assertTrue(value.contains("attachment"), value));
    }

    @Test
    void appliesAStableSortToExport() {
        when(service.export(any(ConditionGroup.class), any(Sort.class)))
                .thenReturn(Mono.just(new byte[]{1, 2, 3}));

        client.post()
                .uri("/items/export")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isOk();

        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(service).export(any(ConditionGroup.class), sort.capture());
        assertEquals("id", sort.getValue().getOrderFor("id").getProperty());
    }

    @Test
    void rejectsSortFieldsOutsideTheAllowListOnList() {
        client.post()
                .uri("/items/list")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"pagination\":{\"sort\":[{\"field\":\"secret\",\"direction\":\"ASC\"}]}}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isEqualTo("INVALID_QUERY");
    }

    @Test
    void parsesRepeatedSortParametersWithTheirDirection() {
        when(service.paginate(any(ConditionGroup.class), any(Pageable.class)))
                .thenReturn(Mono.just(new PageImpl<>(
                        List.of(new ItemDto(1L, "Ada")),
                        org.springframework.data.domain.PageRequest.of(0, 20),
                        1)));

        client.get()
                .uri("/items?sort=name,desc&sort=email,asc")
                .exchange()
                .expectStatus().isOk();

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).paginate(any(ConditionGroup.class), pageable.capture());
        Sort sort = pageable.getValue().getSort();
        assertEquals(Sort.Direction.DESC, sort.getOrderFor("name").getDirection());
        assertEquals(Sort.Direction.ASC, sort.getOrderFor("email").getDirection());
    }

    @Test
    void keepsTheDirectionOfASingleSortParameter() {
        when(service.paginate(any(ConditionGroup.class), any(Pageable.class)))
                .thenReturn(Mono.just(new PageImpl<>(
                        List.of(new ItemDto(1L, "Ada")),
                        org.springframework.data.domain.PageRequest.of(0, 20),
                        1)));

        client.get()
                .uri("/items?sort=name,desc")
                .exchange()
                .expectStatus().isOk();

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).paginate(any(ConditionGroup.class), pageable.capture());
        assertEquals(Sort.Direction.DESC,
                pageable.getValue().getSort().getOrderFor("name").getDirection());
    }

    @Test
    void rejectsAnUnknownSortDirection() {
        client.get()
                .uri("/items?sort=name,sideways")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isEqualTo("INVALID_QUERY");
    }

    @Test
    void rejectsSortFieldsOutsideTheAllowList() {
        client.get()
                .uri("/items?sort=secret,asc")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isEqualTo("INVALID_QUERY");
    }

    @Test
    void rejectsAnOversizedPageOnGet() {
        client.get()
                .uri("/items?size=101")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isEqualTo("INVALID_QUERY");
    }

    @Test
    void rejectsANegativePageOnGet() {
        client.get()
                .uri("/items?page=-1")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isEqualTo("INVALID_QUERY");
    }

    @Test
    void rejectsAnOversizedSearchTerm() {
        String tooLong = "a".repeat(ResourceQuery.MAX_QUERY_LENGTH + 1);

        client.get()
                .uri(uriBuilder -> uriBuilder.path("/items")
                        .queryParam("query", tooLong)
                        .build())
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isEqualTo("INVALID_QUERY");
    }

    @Test
    void doesNotPublishANullStableSortField() {
        TestController withoutStable = new TestController(service, List.of("name", "email"));
        withoutStable.stableSortField = null;

        // Un champ de stabilité désactivé ne doit pas polluer la liste blanche :
        // Set.copyOf() rejecte null, la pagination levait une NullPointerException.
        assertEquals(Set.of("name", "email"), withoutStable.getSortableFields());
    }

    /**
     * Clé composite : {@code getStableSortField()} renvoie {@code null}, donc
     * {@code id} n'appartient pas à la liste blanche. Un corps vide ne doit pas
     * pour autant être rejeté, sinon plus aucun endpoint de lecture ne répond.
     */
    @Test
    void paginatesACompositeKeyResourceWithoutStableSortField() {
        when(service.paginate(any(ConditionGroup.class), any(Pageable.class)))
                .thenReturn(Mono.just(new PageImpl<>(List.of(), Pageable.unpaged(), 0)));

        TestController withoutStable = new TestController(service, List.of("name", "email"));
        withoutStable.stableSortField = null;
        WebTestClient compositeClient = WebTestClient.bindToController(withoutStable)
                .controllerAdvice(new GenericErrorHandler())
                .build();

        compositeClient.post()
                .uri("/items/paginate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isOk();

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).paginate(any(ConditionGroup.class), pageable.capture());
        assertTrue(pageable.getValue().getSort().isUnsorted());
    }

    @Test
    void usesDefaultStableSortField() {
        TestController withDefault = new TestController(service, List.of("name", "email"));

        assertEquals("id", withDefault.getStableSortField());
    }

    @Test
    void usesDefaultMaxListSize() {
        TestController withDefault = new TestController(service, List.of("name", "email"));

        assertEquals(GenericReactiveController.DEFAULT_MAX_LIST_SIZE, withDefault.getMaxListSize());
    }

    @Test
    void usesDefaultExportFileName() {
        TestController withDefault = new TestController(service, List.of("name", "email"));

        assertEquals("export.xlsx", withDefault.getExportFileName());
    }

    @Test
    void paginatesOverPostEndpoint() {
        when(service.paginate(any(ConditionGroup.class), any(Pageable.class)))
                .thenReturn(Mono.just(new PageImpl<>(
                        List.of(new ItemDto(1L, "Ada")),
                        Pageable.unpaged(), 1)));

        client.post()
                .uri("/items/paginate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[0].name").isEqualTo("Ada");
    }

    @Test
    void handlesNullResourceQueryOnPostEndpoints() {
        when(service.list(any(ConditionGroup.class), any(Sort.class)))
                .thenReturn(Flux.empty());

        client.post()
                .uri("/items/list")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void appliesDefaultStableSortOnList() {
        when(service.list(any(ConditionGroup.class), any(Sort.class)))
                .thenReturn(Flux.just(new ItemDto(1L, "Ada")));

        client.post()
                .uri("/items/list")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isOk();

        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(service).list(any(ConditionGroup.class), sort.capture());
        assertEquals("id", sort.getValue().getOrderFor("id").getProperty());
    }

    @RequestMapping("/items")
    private static final class TestController extends GenericReactiveController<Object, ItemDto, Long> {
        private final IService<Object, ItemDto, Long> items;
        private final List<String> searchFields;
        private int maxListSize = DEFAULT_MAX_LIST_SIZE;
        private String stableSortField = "id";

        private TestController(IService<Object, ItemDto, Long> items, List<String> searchFields) {
            this.items = items;
            this.searchFields = searchFields;
        }

        @Override
        protected List<String> getSearchFields() {
            return searchFields;
        }

        @Override
        protected IService<Object, ItemDto, Long> getService() {
            return items;
        }

        @Override
        protected int getMaxListSize() {
            return maxListSize;
        }

        @Override
        protected String getStableSortField() {
            return stableSortField;
        }
    }

    private record ItemDto(Long id, String name) {
    }
}
