package com.axia.starter.service;

import com.axia.starter.export.Exporter;
import com.axia.starter.mapper.BaseMapper;
import com.axia.starter.repository.IGenericRepository;
import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.CustomPageRequest;
import com.axia.starter.specification.GenericSpecificationBuilder;
import com.axia.starter.specification.SpecificationBuilder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Query;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public abstract class GenericService<E, D, ID> implements IService<E, D, ID> {

    protected IGenericRepository<E, ID> repository;
    protected BaseMapper<E, D> mapper;
    protected GenericSpecificationBuilder<E> genericSpecificationBuilder;
    protected Exporter<D> exporter;
    protected R2dbcEntityTemplate template;
    protected Class<E> entityClass;

    protected GenericService(IGenericRepository<E, ID> repository,
                             BaseMapper<E, D> mapper,
                             GenericSpecificationBuilder<E> genericSpecificationBuilder,
                             Exporter<D> exporter,
                             R2dbcEntityTemplate template,
                             Class<E> entityClass) {
        this.repository = repository;
        this.mapper = mapper;
        this.genericSpecificationBuilder = genericSpecificationBuilder;
        this.exporter = exporter;
        this.template = template;
        this.entityClass = entityClass;
    }

    @Override
    public Mono<D> findById(ID id) {
        return repository.findById(id)
                .switchIfEmpty(Mono.error(new RuntimeException("Entity not found")))
                .map(mapper::toDto)
                .flatMap(this::afterFetch);
    }

    @Override
    public Mono<D> create(D dto) {
        return beforeCreate(dto)
                .then(Mono.defer(() -> repository.save(mapper.toEntity(dto))))
                .flatMap(saved -> afterCreate(saved, dto).thenReturn(mapper.toDto(saved)));
    }

    @Override
    public Mono<D> update(ID id, D dto) {
        return repository.findById(id)
                .switchIfEmpty(Mono.error(new RuntimeException("Entity not found")))
                .flatMap(entity -> {
                    mapper.updateEntityFromDto(dto, entity);
                    return beforeUpdate(entity, dto).thenReturn(entity);
                })
                .flatMap(repository::save)
                .flatMap(updated -> afterUpdate(updated, dto).thenReturn(mapper.toDto(updated)));
    }

    @Override
    public Mono<Void> delete(ID id) {
        return repository.findById(id)
                .switchIfEmpty(Mono.error(new RuntimeException("Entity not found")))
                .flatMap(entity -> beforeDelete(entity)
                        .then(repository.deleteById(id))
                        .then(afterDelete(entity)));
    }

    @Override
    public Flux<D> list(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer) {
        SpecificationBuilder<E> builder = SpecificationBuilder.create();
        builderConsumer.accept(builder.and());
        Criteria criteria = builder.build();
        return template.select(Query.query(criteria), entityClass)
                .map(mapper::toDto)
                .flatMap(this::afterFetchList);
    }

    @Override
    public Mono<Page<D>> paginate(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer,
                                  CustomPageRequest pageRequest) {
        SpecificationBuilder<E> builder = SpecificationBuilder.create();
        builderConsumer.accept(builder.and());
        Criteria criteria = builder.build();
        var pageable = pageRequest.toPageable();

        Query query = Query.query(criteria)
                .sort(pageable.getSort())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize());

        Mono<List<D>> content = template.select(query, entityClass)
                .map(mapper::toDto)
                .flatMap(this::afterFetchList)
                .collectList();

        Mono<Long> total = template.count(Query.query(criteria), entityClass);

        return Mono.zip(content, total)
                .map(tuple -> new PageImpl<>(tuple.getT1(), pageable, tuple.getT2()));
    }

    @Override
    public Mono<byte[]> export(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer) {
        SpecificationBuilder<E> builder = SpecificationBuilder.create();
        builderConsumer.accept(builder.and());
        Criteria criteria = builder.build();

        return template.select(Query.query(criteria), entityClass)
                .map(mapper::toDto)
                .flatMap(this::afterFetchList)
                .collectList()
                .map(exporter::export);
    }

    // ============ ConditionGroup ============

    @Override
    public Flux<D> list(ConditionGroup conditionGroup) {
        Criteria criteria = genericSpecificationBuilder.build(conditionGroup);
        return template.select(Query.query(criteria), entityClass)
                .map(mapper::toDto)
                .flatMap(this::afterFetchList);
    }

    @Override
    public Mono<Page<D>> paginate(ConditionGroup conditionGroup, CustomPageRequest pageRequest) {
        Criteria criteria = genericSpecificationBuilder.build(conditionGroup);
        var pageable = pageRequest.toPageable();

        Query query = Query.query(criteria)
                .sort(pageable.getSort())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize());

        Mono<List<D>> content = template.select(query, entityClass)
                .map(mapper::toDto)
                .flatMap(this::afterFetchList)
                .collectList();

        Mono<Long> total = template.count(Query.query(criteria), entityClass);

        return Mono.zip(content, total)
                .map(tuple -> new PageImpl<>(tuple.getT1(), pageable, tuple.getT2()));
    }

    @Override
    public Mono<byte[]> export(ConditionGroup conditionGroup) {
        return list(conditionGroup)
                .collectList()
                .map(exporter::export);
    }

    // Hooks — retournent Mono<Void> pour rester chaînables
    protected Mono<Void> beforeCreate(D dto) {
        return Mono.empty();
    }

    protected Mono<Void> afterCreate(E created, D dto) {
        return Mono.empty();
    }

    protected Mono<Void> beforeUpdate(E toUpdate, D dto) {
        return Mono.empty();
    }

    protected Mono<Void> afterUpdate(E updated, D dto) {
        return Mono.empty();
    }

    protected Mono<Void> beforeDelete(E toDelete) {
        return Mono.empty();
    }

    protected Mono<Void> afterDelete(E entity) {
        return Mono.empty();
    }

    protected Mono<D> afterFetch(D dto) {
        return Mono.just(dto);
    }

    protected Mono<D> afterFetchList(D dto) {
        return Mono.just(dto);
    }
}