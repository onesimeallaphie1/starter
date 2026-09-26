package com.axia.starter.exceptions;

/**
 * Un filtre ou un tri ne peut pas être traduit en critère R2DBC.
 *
 * <p>Levée par le constructeur de critères : champ vide ou de format interdit,
 * opérateur sans valeur, valeur absente pour une comparaison.
 *
 * <p>Traduite en {@code 400 INVALID_QUERY} par le gestionnaire d'erreurs du
 * starter. Les classes {@link InvalidFilterException},
 * {@link InvalidSortException} et {@link ListLimitExceededException} en
 * héritent.
 */
public class SpecificationException extends RuntimeException {

    /**
     * Construit l'exception.
     *
     * @param message description lisible du refus
     */
    public SpecificationException(String message) {
        super(message);
    }

    /**
     * Construit l'exception avec sa cause.
     *
     * @param message description lisible du refus
     * @param cause   cause d'origine
     */
    public SpecificationException(String message, Throwable cause) {
        super(message, cause);
    }
}
