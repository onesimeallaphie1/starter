package com.axia.starter.repository;

import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.data.repository.reactive.ReactiveSortingRepository;

/**
 * Dépôt R2DBC générique, à étendre par l'application.
 *
 * <p>Apporte le CRUD et le tri d'un {@code ReactiveCrudRepository}. Les
 * méthodes de recherche留下 au consommateur : elles dépendent des critères
 * métiers, que le starter ne connaît pas.
 *
 * @param <E>  type de l'entité persistée
 * @param <ID> type de l'identifiant
 */
@NoRepositoryBean
public interface IGenericRepository<E, ID> extends ReactiveCrudRepository<E, ID>, ReactiveSortingRepository<E, ID> {

}