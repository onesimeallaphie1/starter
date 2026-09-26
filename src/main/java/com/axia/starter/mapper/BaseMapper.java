package com.axia.starter.mapper;

import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

/**
 * Contrat de conversion entité / DTO, à implémenter avec MapStruct.
 *
 * <p>L'application fournit une implémentation annotée
 * {@code @Mapper(componentModel = "spring")} ; le starter n'en fournit aucune, pour
 * ne pas imposer de dépendance à l'annotation processing.
 *
 * <pre>{@code
 * @Mapper(componentModel = "spring")
 * public interface UserMapper extends BaseMapper<User, UserDto> {
 * }
 * }</pre>
 *
 * @param <E> type de l'entité persistée
 * @param <D> type du DTO échangé avec le client
 */
public interface BaseMapper<E, D> {

    /**
     * Convertit une entité en DTO.
     *
     * @param entity entité persistée
     * @return le DTO correspondant
     */
    D toDto(E entity);

    /**
     * Convertit un DTO en entité, pour la création.
     *
     * @param dto DTO reçu du client
     * @return l'entité à persister
     */
    E toEntity(D dto);

    /**
     * Recopie un DTO dans une entité existante, sans toucher à sa clé primaire.
     *
     * @param dto    DTO reçu du client
     * @param entity entité déjà chargée, modifiée sur place
     */
    @Mapping(target = "id", ignore = true)
    void updateEntityFromDto(D dto, @MappingTarget E entity);
}
