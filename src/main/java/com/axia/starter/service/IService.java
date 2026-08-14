package com.axia.starter.service;

import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.CustomPageRequest;
import com.axia.starter.specification.SpecificationBuilder;
import org.springframework.data.domain.Page;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.function.Consumer;

public interface IService<E, D, ID> {
    Mono<D> findById(ID id);

    Mono<D> create(D dto);

    Mono<D> update(ID id, D dto);

    Mono<Void> delete(ID id);

    Flux<D> list(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer);

    Mono<Page<D>> paginate(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer, CustomPageRequest pageRequest);

    Mono<byte[]> export(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer);

    Flux<D> list(ConditionGroup conditionGroup);

    Mono<Page<D>> paginate(ConditionGroup conditionGroup, CustomPageRequest pageRequest);

    Mono<byte[]> export(ConditionGroup conditionGroup);
}