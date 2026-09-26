package com.axia.starter.exceptions;

/**
 * Aucune ressource ne correspond à l'identifiant demandé.
 *
 * <p>Traduite en {@code 404 RESOURCE_NOT_FOUND} par le gestionnaire d'erreurs du
 * starter.
 */
public class ResourceNotFoundException extends RuntimeException {

    /**
     * Construit l'exception.
     *
     * @param message description lisible de l'absence
     */
    public ResourceNotFoundException(String message) {
        super(message);
    }

    /**
     * Construit l'exception avec sa cause.
     *
     * @param message description lisible de l'absence
     * @param cause   cause d'origine
     */
    public ResourceNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
