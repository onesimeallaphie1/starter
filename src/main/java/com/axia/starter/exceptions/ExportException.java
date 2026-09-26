package com.axia.starter.exceptions;

/**
 * Erreur technique survenue pendant la génération d'un export.
 *
 * <p>Traduite en {@code 500 EXPORT_FAILED} par le gestionnaire d'erreurs du starter.
 */
public class ExportException extends RuntimeException {

    /**
     * Construit l'exception.
     *
     * @param message description lisible de la panne
     */
    public ExportException(String message) {
        super(message);
    }

    /**
     * Construit l'exception avec sa cause.
     *
     * @param message description lisible de la panne
     * @param cause   cause d'origine
     */
    public ExportException(String message, Throwable cause) {
        super(message, cause);
    }
}
