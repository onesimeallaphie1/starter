package com.axia.starter.export;

/**
 * {@link Exporter} qui déclare un nombre maximal de lignes.
 *
 * <p>Le service lit ce plafond pour interrompre la sélection après
 * {@code maximumRows + 1} éléments : au-delà il lève
 * {@link com.axia.starter.exceptions.ExportLimitExceededException} sans jamais
 * charger le jeu de résultats complet en mémoire.
 *
 * @param <D> type du DTO exporté
 */
public interface LimitedExporter<D> extends Exporter<D> {

    /**
     * Plafond de lignes exportables.
     *
     * @return un entier strictement positif
     */
    int getMaximumRows();
}
