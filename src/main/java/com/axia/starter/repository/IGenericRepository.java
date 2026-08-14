package com.axia.starter.repository;

import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.data.repository.reactive.ReactiveSortingRepository;

@NoRepositoryBean
public interface IGenericRepository<E, ID> extends ReactiveCrudRepository<E, ID>, ReactiveSortingRepository<E, ID> {

}