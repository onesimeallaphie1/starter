package com.axia.starter.exceptions;

/**
 * L'export a été demandé alors qu'aucun exporteur n'est configuré sur le service.
 *
 * <p>Traduite en {@code 501 EXPORT_NOT_CONFIGURED} par le gestionnaire d'erreurs du
 * starter.
 */
public class ExportNotConfiguredException extends RuntimeException {

    /**
     * Construit l'exception avec son message par défaut.
     */
    public ExportNotConfiguredException() {
        super("Aucun exporteur n'est configuré pour ce service");
    }
}
