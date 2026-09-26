package com.axia.starter.response;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;

import java.util.List;

/**
 * Enveloppe de page sérialisée, indépendante de la représentation Spring.
 *
 * <p>Le champ {@code sort} renvoie le tri <em>effectif</em>, champ de stabilité
 * compris : un client peut donc relire l'ORDER BY réellement appliqué, et
 * comprendre pourquoi deux pages peuvent se chevaucher.
 *
 * @param content       éléments de la page
 * @param page          index de la page, à partir de 0
 * @param size          taille demandée
 * @param totalElements nombre total d'éléments correspondant au filtre
 * @param totalPages    nombre total de pages
 * @param first         vrai si c'est la première page
 * @param last          vrai si c'est la dernière page
 * @param sort          tri effectif, stabilisant compris
 * @param <T>           type des éléments
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last,
        List<SortItem> sort) {

    /**
     * Copie les listes en collections immutables.
     *
     * @param content éléments de la page
     * @param page    index de la page
     * @param size    taille demandée
     * @param totalElements nombre total d'éléments
     * @param totalPages    nombre total de pages
     * @param first         vrai si première page
     * @param last          vrai si dernière page
     * @param sort          tri effectif
     * @throws NullPointerException si {@code content} ou {@code sort} est {@code null}
     */
    public PageResponse {
        content = List.copyOf(content);
        sort = List.copyOf(sort);
    }

    /**
     * Convertit une page Spring Data.
     *
     * @param page page source
     * @param <T>  type des éléments
     * @return l'enveloppe correspondante
     */
    public static <T> PageResponse<T> from(Page<T> page) {
        List<SortItem> sort = page.getSort().stream()
                .map(order -> new SortItem(order.getProperty(), order.getDirection()))
                .toList();
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast(),
                sort);
    }

    /**
     * Un critère de tri effectif.
     *
     * @param field     propriété Java
     * @param direction sens du tri
     */
    public record SortItem(String field, Sort.Direction direction) {
    }
}
