package com.axia.starter.service;

import com.axia.starter.enums.SearchOperator;
import com.axia.starter.exceptions.ResourceNotFoundException;
import com.axia.starter.exceptions.TenantRequiredException;
import com.axia.starter.mapper.BaseMapper;
import com.axia.starter.repository.IGenericRepository;
import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.FilterRequest;
import com.axia.starter.specification.GenericSpecificationBuilder;
import com.axia.starter.tenant.TenantAware;
import com.axia.starter.tenant.TenantContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Query;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TenantScopedServiceTest {

    private static final UUID TENANT_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID TENANT_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @Mock
    private IGenericRepository<Item, Long> repository;

    @Mock
    private R2dbcEntityTemplate template;

    private ItemService service;

    @BeforeEach
    void setUp() {
        service = new ItemService(repository, template);
    }

    @Test
    void findByIdReturnsARowOfTheCurrentTenant() {
        when(repository.findById(1L)).thenReturn(Mono.just(new Item(1L, TENANT_A, "a")));

        StepVerifier.create(service.findById(1L).contextWrite(TenantContext.withTenant(TENANT_A)))
                .assertNext(dto -> assertEquals("a", dto.name()))
                .verifyComplete();
    }

    @Test
    void findByIdHidesARowOfAnotherTenantAsNotFound() {
        when(repository.findById(1L)).thenReturn(Mono.just(new Item(1L, TENANT_B, "b")));

        StepVerifier.create(service.findById(1L).contextWrite(TenantContext.withTenant(TENANT_A)))
                .expectError(ResourceNotFoundException.class)
                .verify();
    }

    @Test
    void everyOperationFailsWithoutTenant() {
        StepVerifier.create(service.findById(1L)).expectError(TenantRequiredException.class).verify();
        StepVerifier.create(service.create(new ItemDto(null, null, "x")))
                .expectError(TenantRequiredException.class).verify();
        StepVerifier.create(service.update(1L, new ItemDto(null, null, "x")))
                .expectError(TenantRequiredException.class).verify();
        StepVerifier.create(service.delete(1L)).expectError(TenantRequiredException.class).verify();
        StepVerifier.create(service.list(ConditionGroup.empty()))
                .expectError(TenantRequiredException.class).verify();
        StepVerifier.create(service.paginate(ConditionGroup.empty(), PageRequest.of(0, 10)))
                .expectError(TenantRequiredException.class).verify();

        verifyNoInteractions(repository, template);
    }

    @Test
    void createForcesTheCurrentTenantOverTheOneSentByTheClient() {
        when(repository.save(any(Item.class))).thenAnswer(call -> Mono.just(call.getArgument(0, Item.class)));

        StepVerifier.create(service.create(new ItemDto(null, TENANT_B, "x"))
                        .contextWrite(TenantContext.withTenant(TENANT_A)))
                .assertNext(dto -> assertEquals(TENANT_A, dto.tenantId()))
                .verifyComplete();
    }

    @Test
    void updateCannotMoveARowToAnotherTenant() {
        when(repository.findById(1L)).thenReturn(Mono.just(new Item(1L, TENANT_A, "old")));
        when(repository.save(any(Item.class))).thenAnswer(call -> Mono.just(call.getArgument(0, Item.class)));

        StepVerifier.create(service.update(1L, new ItemDto(1L, TENANT_B, "new"))
                        .contextWrite(TenantContext.withTenant(TENANT_A)))
                .assertNext(dto -> {
                    assertEquals("new", dto.name());
                    assertEquals(TENANT_A, dto.tenantId());
                })
                .verifyComplete();
    }

    @Test
    void updateAndDeleteRefuseARowOfAnotherTenant() {
        when(repository.findById(1L)).thenReturn(Mono.just(new Item(1L, TENANT_B, "b")));

        StepVerifier.create(service.update(1L, new ItemDto(1L, null, "x"))
                        .contextWrite(TenantContext.withTenant(TENANT_A)))
                .expectError(ResourceNotFoundException.class).verify();
        StepVerifier.create(service.delete(1L).contextWrite(TenantContext.withTenant(TENANT_A)))
                .expectError(ResourceNotFoundException.class).verify();

        verify(repository, never()).save(any());
        verify(repository, never()).deleteById(any(Long.class));
    }

    @Test
    void listRestrictsTheQueryToTheCurrentTenant() {
        when(template.select(any(Query.class), eq(Item.class))).thenReturn(Flux.empty());

        StepVerifier.create(service.list(ConditionGroup.empty()).contextWrite(TenantContext.withTenant(TENANT_A)))
                .verifyComplete();

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(template).select(query.capture(), eq(Item.class));
        assertEquals("tenantId = '" + TENANT_A + "'", sql(query.getValue()));
    }

    @Test
    void theTenantFilterWrapsAClientOrGroupSoItCannotBeEscaped() {
        when(template.select(any(Query.class), eq(Item.class))).thenReturn(Flux.empty());
        when(template.count(any(Query.class), eq(Item.class))).thenReturn(Mono.just(0L));
        ConditionGroup orGroup = ConditionGroup.builder()
                .operator(com.axia.starter.enums.LogicalOperator.OR)
                .conditions(List.of(nameIs("a"), nameIs("b")))
                .build();

        StepVerifier.create(service.paginate(orGroup, PageRequest.of(0, 10))
                        .contextWrite(TenantContext.withTenant(TENANT_A)))
                .expectNextCount(1)
                .verifyComplete();

        ArgumentCaptor<Query> content = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<Query> count = ArgumentCaptor.forClass(Query.class);
        verify(template).select(content.capture(), eq(Item.class));
        verify(template).count(count.capture(), eq(Item.class));
        String expected = "tenantId = '" + TENANT_A + "' AND ((name = 'a' OR (name = 'b')))";
        assertEquals(expected, sql(content.getValue()));
        assertEquals(expected, sql(count.getValue()));
    }

    private static FilterRequest nameIs(Object value) {
        return FilterRequest.builder().field("name").operation(SearchOperator.EQUALS).value(value).build();
    }

    private static String sql(Query query) {
        return query.getCriteria().map(Object::toString).orElse("");
    }

    private static class ItemService extends GenericService<Item, ItemDto, Long> {
        ItemService(IGenericRepository<Item, Long> repository, R2dbcEntityTemplate template) {
            super(repository, new ItemMapper(), new GenericSpecificationBuilder(), null, template, Item.class);
        }
    }

    private static final class ItemMapper implements BaseMapper<Item, ItemDto> {
        @Override
        public ItemDto toDto(Item entity) {
            return new ItemDto(entity.id, entity.tenantId, entity.name);
        }

        @Override
        public Item toEntity(ItemDto dto) {
            return new Item(dto.id(), dto.tenantId(), dto.name());
        }

        @Override
        public void updateEntityFromDto(ItemDto dto, Item entity) {
            entity.name = dto.name();
            entity.tenantId = dto.tenantId();
        }
    }

    private static final class Item implements TenantAware<UUID> {
        private Long id;
        private UUID tenantId;
        private String name;

        private Item(Long id, UUID tenantId, String name) {
            this.id = id;
            this.tenantId = tenantId;
            this.name = name;
        }

        @Override
        public UUID getTenantId() {
            return tenantId;
        }

        @Override
        public void setTenantId(UUID tenantId) {
            this.tenantId = tenantId;
        }
    }

    private record ItemDto(Long id, UUID tenantId, String name) {
    }
}
