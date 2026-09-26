package com.axia.starter.exceptions;

/**
 * La liste demandée dépasse le nombre maximal d'éléments renvoyables.
 *
 * <p>Traduite en {@code 400 LIST_LIMIT_EXCEEDED} par le gestionnaire d'erreurs du
 * starter ; le client doit passer par l'endpoint de pagination.
 */
public class ListLimitExceededException extends SpecificationException {

    /** Plafond configuré sur le contrôleur. */
    private final int maximumRows;

    /**
     * Construit l'exception, avec un message qui redirige vers la pagination.
     *
     * @param maximumRows plafond configuré sur le contrôleur
     */
    public ListLimitExceededException(int maximumRows) {
        super("La liste est limitée à " + maximumRows
                + " éléments. Utilisez l'endpoint de pagination.");
        this.maximumRows = maximumRows;
    }

    /**
     * Plafond configuré sur le contrôleur.
     *
     * @return le plafond configuré
     */
    public int getMaximumRows() {
        return maximumRows;
    }
}
