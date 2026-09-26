package com.axia.starter.exceptions;

/**
 * La sélection dépasse le nombre de lignes exportables.
 *
 * <p>Traduite en {@code 400 EXPORT_LIMIT_EXCEEDED} par le gestionnaire d'erreurs du
 * starter. Le service interrompt sa sélection une ligne au-delà du plafond : le
 * nombre reported dans le message est donc {@code plafond + 1}, pas le total réel.
 */
public class ExportLimitExceededException extends RuntimeException {

    /** Plafond configuré sur l'exporteur. */
    private final int maximumRows;

    /** Lignes sélectionnées avant abandon. */
    private final int actualRows;

    /**
     * Construit l'exception.
     *
     * @param maximumRows plafond configuré sur l'exporteur
     * @param actualRows  lignes effectivement sélectionnées, au moins {@code maximumRows + 1}
     */
    public ExportLimitExceededException(int maximumRows, int actualRows) {
        super("L'export est limité à " + maximumRows + " lignes, mais " + actualRows + " ont été sélectionnées");
        this.maximumRows = maximumRows;
        this.actualRows = actualRows;
    }

    /**
     * Plafond configuré sur l'exporteur.
     *
     * @return le plafond configuré
     */
    public int getMaximumRows() {
        return maximumRows;
    }

    /**
     * Lignes sélectionnées avant abandon.
     *
     * @return le nombre de lignes sélectionnées avant abandon
     */
    public int getActualRows() {
        return actualRows;
    }
}
