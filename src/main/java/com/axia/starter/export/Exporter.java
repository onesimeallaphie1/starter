package com.axia.starter.export;

import java.util.List;

/**
 * Produit un fichier binaire à partir d'une liste de DTO.
 *
 * <p>L'implémentation est fournie par l'application et injectée dans
 * {@link com.axia.starter.service.GenericService}. Implémentez
 * {@link LimitedExporter} pour en plus plafonner le nombre de lignes.
 *
 * @param <D> type du DTO exporté
 */
public interface Exporter<D> {

    /**
     * Génère le fichier.
     *
     * <p>Appelé sur un scheduler {@code boundedElastic} : l'implémentation peut
     * effectuer un travail bloquant sans bloquer le reactor.
     *
     * @param entities lignes à exporter, jamais {@code null}
     * @return le contenu du fichier
     * @throws com.axia.starter.exceptions.ExportException si la génération échoue
     */
    byte[] export(List<D> entities);
}
