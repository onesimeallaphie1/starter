package com.axia.starter.exceptions;

/**
 * Un filtre est syntaxiquement valide mais interdit par la politique en vigueur.
 *
 * <p>Traduite en {@code 400 INVALID_QUERY} par le gestionnaire d'erreurs du starter.
 */
public class InvalidFilterException extends SpecificationException {

    /**
     * Construit l'exception.
     *
     * @param message description du refus
     */
    public InvalidFilterException(String message) {
        super(message);
    }
}
