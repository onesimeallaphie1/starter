package com.axia.starter.service;

import com.axia.starter.request.ConditionGroup;
import com.axia.starter.request.CustomPageRequest;
import com.axia.starter.specification.SpecificationBuilder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.function.Consumer;

/**
 * Contrat CRUD réactif d'une ressource, à implémenter via
 * {@link GenericService}.
 *
 * <p>Deux familles de surcharge coexistent :
 *
 * <ul>
 *   <li>les surcharges prenant un {@link Consumer} de
 *       {@link SpecificationBuilder.GroupBuilder} expriment des règles métier que le
 *       client ne doit pas pouvoir retirer (tenant, soft-delete…) ;</li>
 *   <li>les surcharges prenant un {@link ConditionGroup} traduisent un filtre
 *       arbitraire, généralement issu d'un corps JSON.</li>
 * </ul>
 *
 * <p>Les implémentations n'appliquent ni n'interprètent les filtres : elles les
 * convertissent en critères et les délèguent. La validation des champs autorisés
 * appartient au contrôleur.
 *
 * @param <E>  type de l'entité persistée
 * @param <D>  type du DTO échangé avec le client
 * @param <ID> type de l'identifiant
 */
public interface IService<E, D, ID> {

    /**
     * Récupère une ressource par son identifiant.
     *
     * @param id identifiant recherché
     * @return le DTO correspondant
     * @throws com.axia.starter.exceptions.ResourceNotFoundException si rien ne correspond
     */
    Mono<D> findById(ID id);

    /**
     * Crée une ressource.
     *
     * @param dto contenu à persister
     * @return le DTO de la ressource enregistrée
     */
    Mono<D> create(D dto);

    /**
     * Met à jour une ressource existante. L'identifiant du DTO est ignoré.
     *
     * @param id  identifiant ciblé
     * @param dto nouveaux valeurs
     * @return le DTO mis à jour
     * @throws com.axia.starter.exceptions.ResourceNotFoundException si rien ne correspond
     */
    Mono<D> update(ID id, D dto);

    /**
     * Supprime une ressource.
     *
     * @param id identifiant ciblé
     * @return un {@link Mono} vide une fois la suppression effective
     * @throws com.axia.starter.exceptions.ResourceNotFoundException si rien ne correspond
     */
    Mono<Void> delete(ID id);

    /**
     * Liste les ressources correspondant à des règles métier.
     *
     * @param builderConsumer composition des critères
     * @return le flux de DTO
     */
    Flux<D> list(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer);

    /**
     * Pagination d'une recherche métier.
     *
     * @param builderConsumer composition des critères
     * @param pageRequest      page et tri validés
     * @return la page de DTO
     */
    Mono<Page<D>> paginate(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer,
                           CustomPageRequest pageRequest);

    /**
     * Pagination d'une recherche métier avec un {@link Pageable} déjà construit.
     *
     * @param builderConsumer composition des critères
     * @param pageable        page et tri
     * @return la page de DTO
     */
    Mono<Page<D>> paginate(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer,
                           Pageable pageable);

    /**
     * Export d'une recherche métier. Échoue si aucun exporteur n'est configuré.
     *
     * @param builderConsumer composition des critères
     * @return le contenu du fichier généré
     * @throws com.axia.starter.exceptions.ExportNotConfiguredException si aucun exporteur
     * @throws com.axia.starter.exceptions.ExportLimitExceededException  si le plafond est dépassé
     */
    Mono<byte[]> export(Consumer<SpecificationBuilder.GroupBuilder<E>> builderConsumer);

    /**
     * Liste non triée.
     *
     * @param conditionGroup filtre, ou {@code null} pour tout sélectionner
     * @return le flux de DTO
     */
    Flux<D> list(ConditionGroup conditionGroup);

    /**
     * Liste triée, pour un ordre de sortie déterministe.
     *
     * @param conditionGroup filtre, ou {@code null} pour tout sélectionner
     * @param sort           ordre de tri ; {@code null} ou non trié est accepté
     * @return le flux de DTO
     */
    Flux<D> list(ConditionGroup conditionGroup, Sort sort);

    /**
     * Pagination d'un filtre arbitraire.
     *
     * @param conditionGroup filtre, ou {@code null} pour tout sélectionner
     * @param pageRequest     page et tri validés
     * @return la page de DTO
     */
    Mono<Page<D>> paginate(ConditionGroup conditionGroup, CustomPageRequest pageRequest);

    /**
     * Pagination d'un filtre arbitraire avec un {@link Pageable} déjà construit.
     *
     * @param conditionGroup filtre, ou {@code null} pour tout sélectionner
     * @param pageable        page et tri
     * @return la page de DTO
     */
    Mono<Page<D>> paginate(ConditionGroup conditionGroup, Pageable pageable);

    /**
     * Export d'un filtre arbitraire.
     *
     * @param conditionGroup filtre, ou {@code null} pour tout sélectionner
     * @return le contenu du fichier généré
     * @throws com.axia.starter.exceptions.ExportNotConfiguredException si aucun exporteur
     */
    Mono<byte[]> export(ConditionGroup conditionGroup);

    /**
     * Export trié, pour un ordre de sortie déterministe.
     *
     * @param conditionGroup filtre, ou {@code null} pour tout sélectionner
     * @param sort           ordre de tri ; {@code null} ou non trié est accepté
     * @return le contenu du fichier généré
     * @throws com.axia.starter.exceptions.ExportNotConfiguredException si aucun exporteur
     * @throws com.axia.starter.exceptions.ExportLimitExceededException  si le plafond est dépassé
     */
    Mono<byte[]> export(ConditionGroup conditionGroup, Sort sort);
}
