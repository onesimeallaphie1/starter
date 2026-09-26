package com.axia.starter.service;

import com.axia.starter.enums.SearchOperator;
import com.axia.starter.exceptions.ExportException;
import com.axia.starter.exceptions.ExportNotConfiguredException;
import com.axia.starter.exceptions.ResourceNotFoundException;
import com.axia.starter.export.Exporter;
import com.axia.starter.export.LimitedExporter;
import com.axia.starter.mapper.BaseMapper;
import com.axia.starter.repository.IGenericRepository;
import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.CustomPageRequest;
import com.axia.starter.request.FilterRequest;
import com.axia.starter.specification.GenericSpecificationBuilder;
import com.axia.starter.specification.SpecificationBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Query;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GenericServiceTest {

    @Mock
    private IGenericRepository<TestEntity, Long> repository;

    @Mock
    private R2dbcEntityTemplate template;

    @Mock
    private Exporter<TestDto> exporter;

    private TestService service;

    @BeforeEach
    void setUp() {
        service = new TestService(repository, new TestMapper(), new GenericSpecificationBuilder(),
                exporter, template, TestEntity.class);
    }

    @Test
    void findByIdMapsTheEntityAndRunsAfterFetch() {
        TestEntity entity = new TestEntity(1L, "Ada");
        when(repository.findById(1L)).thenReturn(Mono.just(entity));

        StepVerifier.create(service.findById(1L))
                .assertNext(dto -> {
                    assertEquals(1L, dto.id());
                    assertEquals("Ada", dto.name());
                })
                .verifyComplete();

        assertEquals(1, service.afterFetchCalls);
    }

    @Test
    void findByIdReportsMissingEntities() {
        when(repository.findById(1L)).thenReturn(Mono.empty());

        StepVerifier.create(service.findById(1L))
                .expectErrorSatisfies(error -> {
                    assertInstanceOf(ResourceNotFoundException.class, error);
                    assertTrue(error.getMessage().contains("1"));
                })
                .verify();
    }

    @Test
    void createMapsPersistsAndRunsLifecycleHooks() {
        TestDto dto = new TestDto(null, "Grace");
        TestEntity saved = new TestEntity(10L, "Grace");
        when(repository.save(any(TestEntity.class))).thenReturn(Mono.just(saved));

        StepVerifier.create(service.create(dto))
                .assertNext(result -> {
                    assertEquals(10L, result.id());
                    assertEquals("Grace", result.name());
                })
                .verifyComplete();

        verify(repository).save(any(TestEntity.class));
        assertEquals(1, service.beforeCreateCalls);
        assertEquals(1, service.afterCreateCalls);
    }

    @Test
    void updateMapsExistingEntityAndPersistsIt() {
        TestEntity existing = new TestEntity(2L, "old");
        when(repository.findById(2L)).thenReturn(Mono.just(existing));
        when(repository.save(any(TestEntity.class))).thenAnswer(invocation ->
                Mono.just(invocation.getArgument(0, TestEntity.class)));

        StepVerifier.create(service.update(2L, new TestDto(999L, "new")))
                .assertNext(result -> {
                    assertEquals(2L, result.id());
                    assertEquals("new", result.name());
                })
                .verifyComplete();

        assertEquals(2L, existing.id);
        verify(repository).save(existing);
        assertEquals(1, service.beforeUpdateCalls);
        assertEquals(1, service.afterUpdateCalls);
    }

    @Test
    void updateDoesNotSaveWhenEntityDoesNotExist() {
        when(repository.findById(3L)).thenReturn(Mono.empty());

        StepVerifier.create(service.update(3L, new TestDto(null, "missing")))
                .expectError(ResourceNotFoundException.class)
                .verify();

        verify(repository, never()).save(any(TestEntity.class));
    }

    @Test
    void deleteChecksExistenceThenDeletesAndRunsHook() {
        TestEntity entity = new TestEntity(4L, "delete");
        when(repository.findById(4L)).thenReturn(Mono.just(entity));
        when(repository.deleteById(4L)).thenReturn(Mono.empty());

        StepVerifier.create(service.delete(4L)).verifyComplete();

        verify(repository).deleteById(4L);
        assertEquals(1, service.beforeDeleteCalls);
        assertEquals(1, service.afterDeleteCalls);
    }

    @Test
    void deleteDoesNotDeleteWhenEntityDoesNotExist() {
        when(repository.findById(5L)).thenReturn(Mono.empty());

        StepVerifier.create(service.delete(5L))
                .expectError(ResourceNotFoundException.class)
                .verify();

        verify(repository, never()).deleteById(any(Long.class));
    }

    @Test
    void createRejectsNullDtoBeforeTouchingRepository() {
        assertThrows(NullPointerException.class, () -> service.create(null));
        assertThrows(NullPointerException.class, () -> service.update(1L, null));
        verifyNoInteractions(repository);
    }

    @Test
    void propagatesRepositoryAndLifecycleErrors() {
        RuntimeException databaseError = new IllegalStateException("database unavailable");
        when(repository.save(any(TestEntity.class))).thenReturn(Mono.error(databaseError));

        StepVerifier.create(service.create(new TestDto(null, "error")))
                .expectErrorSatisfies(error -> assertEquals(databaseError, error))
                .verify();

        service.beforeCreateError = new IllegalStateException("hook failed");

        StepVerifier.create(service.create(new TestDto(null, "hook")))
                .expectErrorMessage("hook failed")
                .verify();
    }

    @Test
    void listBuildsCriteriaMapsAndRunsListHook() {
        TestEntity first = new TestEntity(1L, "Ada");
        TestEntity second = new TestEntity(2L, "Grace");
        when(template.select(any(Query.class), eq(TestEntity.class))).thenReturn(Flux.just(first, second));

        StepVerifier.create(service.list(group -> group.eq("name", "Ada")))
                .expectNext(new TestDto(1L, "Ada"))
                .expectNext(new TestDto(2L, "Grace"))
                .verifyComplete();

        ArgumentCaptor<Query> queryCaptor = ArgumentCaptor.forClass(Query.class);
        verify(template).select(queryCaptor.capture(), eq(TestEntity.class));
        assertEquals("name = 'Ada'", queryCaptor.getValue().getCriteria().orElseThrow().toString());
        assertEquals(2, service.afterFetchListCalls);
    }

    @Test
    void listAcceptsConditionGroup() {
        when(template.select(any(Query.class), eq(TestEntity.class))).thenReturn(Flux.empty());
        ConditionGroup group = ConditionGroup.builder()
                .conditions(List.of(FilterRequest.builder()
                        .field("status")
                        .operation(SearchOperator.EQUALS)
                        .value("active")
                        .build()))
                .build();

        StepVerifier.create(service.list(group)).verifyComplete();

        verify(template).select(any(Query.class), eq(TestEntity.class));
    }

    @Test
    void appliesTheRequestedSortToList() {
        when(template.select(any(Query.class), eq(TestEntity.class))).thenReturn(Flux.empty());

        StepVerifier.create(service.list(ConditionGroup.empty(), Sort.by(Sort.Order.desc("name"))))
                .verifyComplete();

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(template).select(query.capture(), eq(TestEntity.class));
        assertEquals(Sort.by(Sort.Order.desc("name")), query.getValue().getSort());
    }

    @Test
    void appliesTheRequestedSortToExport() {
        when(template.select(any(Query.class), eq(TestEntity.class))).thenReturn(Flux.empty());
        when(exporter.export(anyList())).thenReturn(new byte[]{1});

        StepVerifier.create(service.export(ConditionGroup.empty(), Sort.by(Sort.Order.asc("id"))))
                .expectNextCount(1)
                .verifyComplete();

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(template).select(query.capture(), eq(TestEntity.class));
        assertEquals(Sort.by(Sort.Order.asc("id")), query.getValue().getSort());
    }

    @Test
    void leavesTheQueryUnsortedWhenNoSortIsRequested() {
        when(template.select(any(Query.class), eq(TestEntity.class))).thenReturn(Flux.empty());

        StepVerifier.create(service.list(ConditionGroup.empty())).verifyComplete();

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(template).select(query.capture(), eq(TestEntity.class));
        assertTrue(query.getValue().getSort().isUnsorted());
    }

    @Test
    void paginatesWithPageableAndCount() {
        TestEntity first = new TestEntity(1L, "Ada");
        TestEntity second = new TestEntity(2L, "Grace");
        when(template.select(any(Query.class), eq(TestEntity.class))).thenReturn(Flux.just(first, second));
        when(template.count(any(Query.class), eq(TestEntity.class))).thenReturn(Mono.just(5L));
        CustomPageRequest request = CustomPageRequest.builder()
                .page(1)
                .size(2)
                .sort(List.of(com.axia.starter.request.SortRequest.builder()
                        .field("name")
                        .direction(Sort.Direction.DESC)
                        .build()))
                .build();

        StepVerifier.create(service.paginate(ConditionGroup.empty(), request))
                .assertNext(page -> {
                    assertEquals(List.of(new TestDto(1L, "Ada"), new TestDto(2L, "Grace")), page.getContent());
                    assertEquals(5, page.getTotalElements());
                    assertEquals(1, page.getNumber());
                    assertEquals(3, page.getTotalPages());
                    assertEquals(2, page.getSize());
                })
                .verifyComplete();

        ArgumentCaptor<Query> contentQuery = ArgumentCaptor.forClass(Query.class);
        verify(template).select(contentQuery.capture(), eq(TestEntity.class));
        assertEquals(2, contentQuery.getValue().getOffset());
        assertEquals(2, contentQuery.getValue().getLimit());
        assertEquals("name", contentQuery.getValue().getSort().getOrderFor("name").getProperty());
        verify(template).count(any(Query.class), eq(TestEntity.class));
    }

    @Test
    void paginatesFromSpecificationConsumer() {
        when(template.select(any(Query.class), eq(TestEntity.class))).thenReturn(Flux.empty());
        when(template.count(any(Query.class), eq(TestEntity.class))).thenReturn(Mono.just(0L));
        Pageable pageable = PageRequest.of(0, 5);

        StepVerifier.create(service.paginate(group -> group.eq("active", true), pageable))
                .assertNext(page -> {
                    assertTrue(page.getContent().isEmpty());
                    assertEquals(0, page.getTotalElements());
                })
                .verifyComplete();

        verify(template).count(any(Query.class), eq(TestEntity.class));
    }

    @Test
    void rejectsMissingPaginationArguments() {
        assertThrows(NullPointerException.class,
                () -> service.paginate(ConditionGroup.empty(), (CustomPageRequest) null));
        assertThrows(NullPointerException.class,
                () -> service.paginate(ConditionGroup.empty(), (Pageable) null));
    }

    @Test
    void rejectsNullBuilderConsumer() {
        assertThrows(NullPointerException.class,
                () -> service.list((Consumer<SpecificationBuilder.GroupBuilder<TestEntity>>) null));
        assertThrows(NullPointerException.class,
                () -> service.export((Consumer<SpecificationBuilder.GroupBuilder<TestEntity>>) null));
    }

    @Test
    void propagatesErrorsFromAfterFetchHooks() {
        TestEntity entity = new TestEntity(1L, "Ada");
        when(repository.findById(1L)).thenReturn(Mono.just(entity));
        service.afterFetchError = new IllegalStateException("hook failed");

        StepVerifier.create(service.findById(1L))
                .expectErrorMessage("hook failed")
                .verify();
    }

    @Test
    void exportsSelectedEntitiesOnBoundedElastic() {
        TestEntity entity = new TestEntity(1L, "Ada");
        when(template.select(any(Query.class), eq(TestEntity.class))).thenReturn(Flux.just(entity));
        AtomicReference<String> exporterThread = new AtomicReference<>();
        byte[] expected = {1, 2, 3};
        when(exporter.export(anyList())).thenAnswer(invocation -> {
            exporterThread.set(Thread.currentThread().getName());
            return expected;
        });

        StepVerifier.create(service.export(ConditionGroup.empty()))
                .expectNext(expected)
                .verifyComplete();

        assertTrue(exporterThread.get().contains("boundedElastic"));
        ArgumentCaptor<List<TestDto>> entities = ArgumentCaptor.forClass(List.class);
        verify(exporter).export(entities.capture());
        assertEquals(List.of(new TestDto(1L, "Ada")), entities.getValue());
    }

    @Test
    void wrapsUnexpectedExporterFailures() {
        when(template.select(any(Query.class), eq(TestEntity.class))).thenReturn(Flux.empty());
        when(exporter.export(anyList())).thenThrow(new IllegalStateException("broken exporter"));

        StepVerifier.create(service.export(ConditionGroup.empty()))
                .expectErrorSatisfies(error -> {
                    assertInstanceOf(ExportException.class, error);
                    assertEquals("broken exporter", error.getCause().getMessage());
                })
                .verify();
    }

    @Test
    void preservesExportExceptionFromExporter() {
        ExportException expected = new ExportException("invalid workbook");
        when(template.select(any(Query.class), eq(TestEntity.class))).thenReturn(Flux.empty());
        when(exporter.export(anyList())).thenThrow(expected);

        StepVerifier.create(service.export(ConditionGroup.empty()))
                .expectErrorSatisfies(error -> assertEquals(expected, error))
                .verify();
    }

    @Test
    void reportsExportLimitBeforeCallingExporter() {
        TestService limited = new TestService(repository, new TestMapper(), new GenericSpecificationBuilder(),
                new OneRowExporter(), template, TestEntity.class);
        when(template.select(any(Query.class), eq(TestEntity.class))).thenReturn(Flux.just(
                new TestEntity(1L, "Ada"), new TestEntity(2L, "Grace")));

        StepVerifier.create(limited.export(ConditionGroup.empty()))
                .expectError(com.axia.starter.exceptions.ExportLimitExceededException.class)
                .verify();
    }

    @Test
    void reportsMissingExporterBeforeQuerying() {
        TestService withoutExporter = new TestService(repository, new TestMapper(), new GenericSpecificationBuilder(),
                null, template, TestEntity.class);

        StepVerifier.create(withoutExporter.export(ConditionGroup.empty()))
                .expectError(ExportNotConfiguredException.class)
                .verify();

        verifyNoInteractions(template);
    }

    @Test
    void constructorRejectsRequiredDependencies() {
        assertThrows(NullPointerException.class, () -> new TestService(null, new TestMapper(),
                new GenericSpecificationBuilder(), exporter, template, TestEntity.class));
        assertThrows(NullPointerException.class, () -> new TestService(repository, null,
                new GenericSpecificationBuilder(), exporter, template, TestEntity.class));
        assertThrows(NullPointerException.class, () -> new TestService(repository, new TestMapper(),
                null, exporter, template, TestEntity.class));
        assertThrows(NullPointerException.class, () -> new TestService(repository, new TestMapper(),
                new GenericSpecificationBuilder(), exporter, null, TestEntity.class));
        assertThrows(NullPointerException.class, () -> new TestService(repository, new TestMapper(),
                new GenericSpecificationBuilder(), exporter, template, null));
    }

    private static final class TestService extends GenericService<TestEntity, TestDto, Long> {
        private int beforeCreateCalls;
        private int afterCreateCalls;
        private int beforeUpdateCalls;
        private int afterUpdateCalls;
        private int beforeDeleteCalls;
        private int afterDeleteCalls;
        private int afterFetchCalls;
        private int afterFetchListCalls;
        private RuntimeException beforeCreateError;
        private RuntimeException afterFetchError;

        private TestService(IGenericRepository<TestEntity, Long> repository,
                            BaseMapper<TestEntity, TestDto> mapper,
                            GenericSpecificationBuilder specificationBuilder,
                            Exporter<TestDto> exporter,
                            R2dbcEntityTemplate template,
                            Class<TestEntity> entityClass) {
            super(repository, mapper, specificationBuilder, exporter, template, entityClass);
        }

        @Override
        protected Mono<Void> beforeCreate(TestDto dto) {
            beforeCreateCalls++;
            return beforeCreateError == null ? Mono.empty() : Mono.error(beforeCreateError);
        }

        @Override
        protected Mono<Void> afterCreate(TestEntity created, TestDto dto) {
            afterCreateCalls++;
            return Mono.empty();
        }

        @Override
        protected Mono<Void> beforeUpdate(TestEntity toUpdate, TestDto dto) {
            beforeUpdateCalls++;
            return Mono.empty();
        }

        @Override
        protected Mono<Void> afterUpdate(TestEntity updated, TestDto dto) {
            afterUpdateCalls++;
            return Mono.empty();
        }

        @Override
        protected Mono<Void> beforeDelete(TestEntity toDelete) {
            beforeDeleteCalls++;
            return Mono.empty();
        }

        @Override
        protected Mono<Void> afterDelete(TestEntity entity) {
            afterDeleteCalls++;
            return Mono.empty();
        }

        @Override
        protected Mono<TestDto> afterFetch(TestDto dto) {
            afterFetchCalls++;
            return afterFetchError == null ? Mono.just(dto) : Mono.error(afterFetchError);
        }

        @Override
        protected Mono<TestDto> afterFetchList(TestDto dto) {
            afterFetchListCalls++;
            return Mono.just(dto);
        }
    }

    private static final class TestMapper implements BaseMapper<TestEntity, TestDto> {
        @Override
        public TestDto toDto(TestEntity entity) {
            return new TestDto(entity.id, entity.name);
        }

        @Override
        public TestEntity toEntity(TestDto dto) {
            return new TestEntity(dto.id, dto.name);
        }

        @Override
        public void updateEntityFromDto(TestDto dto, TestEntity entity) {
            entity.name = dto.name;
        }
    }

    private static final class TestEntity {
        private Long id;
        private String name;

        private TestEntity(Long id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private record TestDto(Long id, String name) {
    }

    private static final class OneRowExporter implements LimitedExporter<TestDto> {
        @Override
        public int getMaximumRows() {
            return 1;
        }

        @Override
        public byte[] export(List<TestDto> entities) {
            throw new IllegalStateException("should not export");
        }
    }
}
