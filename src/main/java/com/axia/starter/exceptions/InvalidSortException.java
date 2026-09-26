package com.axia.starter.exceptions;

/**
 * Un critère de tri est vide, hors liste blanche, ou trop nombreux.
 *
 * <p>Traduite en {@code 400 INVALID_QUERY} par le gestionnaire d'erreurs du starter.
 */
public class InvalidSortException extends SpecificationException {

    /**
     * Construit l'exception.
     *
     * @param message description du refus
     */
    public InvalidSortException(String message) {
        super(message);
    }
}
