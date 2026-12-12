package com.axia.starter.errors;

import com.axia.starter.exceptions.ExportException;
import com.axia.starter.exceptions.ExportLimitExceededException;
import com.axia.starter.exceptions.ExportNotConfiguredException;
import com.axia.starter.exceptions.ListLimitExceededException;
import com.axia.starter.exceptions.ResourceNotFoundException;
import com.axia.starter.exceptions.SpecificationException;
import com.axia.starter.exceptions.TenantRequiredException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebInputException;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Traduit les exceptions du starter en {@link ProblemDetail} RFC 7807.
 *
 * <p>Priorité basse à dessein : dans une application consommatrice, un
 * {@code @RestControllerAdvice} déclaré par l'utilisateur est consulté avant
 * celui-ci et peut donc prendre le dessus sur les exceptions du starter. Ce
 * advice n'est qu'un filet de sécurité pour les types que le starter lève
 * lui-même ; il ne définit pas une enveloppe d'erreur globale.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class GenericErrorHandler {

    /**
     * Instancié par l'auto-configuration ; le conseil n'a pas d'état.
     */
    public GenericErrorHandler() {
    }

    /**
     * Aucune ressource ne correspond à l'identifiant demandé.
     *
     * @param exception ressource absente
     * @return {@code 404} {@code RESOURCE_NOT_FOUND}
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(ResourceNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", exception.getMessage());
    }

    /**
     * Filtre, tri ou spécification invalide.
     *
     * @param exception erreur de requête
     * @return {@code 400} {@code INVALID_QUERY}
     */
    @ExceptionHandler(SpecificationException.class)
    public ResponseEntity<ProblemDetail> handleSpecification(SpecificationException exception) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_QUERY", exception.getMessage());
    }

    /**
     * Export au-delà du plafond de lignes.
     *
     * @param exception dépassement du plafond
     * @return {@code 400} {@code EXPORT_LIMIT_EXCEEDED}
     */
    @ExceptionHandler(ExportLimitExceededException.class)
    public ResponseEntity<ProblemDetail> handleExportLimit(ExportLimitExceededException exception) {
        return problem(HttpStatus.BAD_REQUEST, "EXPORT_LIMIT_EXCEEDED", exception.getMessage());
    }

    /**
     * Export demandé sans exporteur configuré.
     *
     * @param exception absence d'exporteur
     * @return {@code 501} {@code EXPORT_NOT_CONFIGURED}
     */
    @ExceptionHandler(ExportNotConfiguredException.class)
    public ResponseEntity<ProblemDetail> handleMissingExporter(ExportNotConfiguredException exception) {
        return problem(HttpStatus.NOT_IMPLEMENTED, "EXPORT_NOT_CONFIGURED", exception.getMessage());
    }

    /**
     * Liste au-delà du plafond d'éléments.
     *
     * <p>Statut {@code 400} et non {@code 413} : ce dernier décrit la taille de la
     * <em>requête</em>, alors que la requête ici est minuscule — c'est le résultat
     * qui serait trop volumineux. {@code 400} invite le client à corriger sa
     * requête, ce que le message indique déjà (« utilisez l'endpoint de
     * pagination »).
     *
     * @param exception dépassement du plafond
     * @return {@code 400} {@code LIST_LIMIT_EXCEEDED}
     */
    @ExceptionHandler(ListLimitExceededException.class)
    public ResponseEntity<ProblemDetail> handleListLimit(ListLimitExceededException exception) {
        return problem(HttpStatus.BAD_REQUEST, "LIST_LIMIT_EXCEEDED", exception.getMessage());
    }

    /**
     * Panne survenue pendant la génération du fichier.
     *
     * @param exception erreur d'export
     * @return {@code 500} {@code EXPORT_FAILED}
     */
    @ExceptionHandler(ExportException.class)
    public ResponseEntity<ProblemDetail> handleExport(ExportException exception) {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "EXPORT_FAILED", exception.getMessage());
    }

    /**
     * Échec de Bean Validation sur le corps de la requête.
     *
     * @param exception erreurs de validation, avec leurs chemins de champ
     * @return {@code 400} {@code VALIDATION_ERROR} et le détail par champ
     */
    /**
     * Opération sur une entité cloisonnée sans tenant courant.
     *
     * @param exception exception levée par le service
     * @return une réponse {@code 403 TENANT_REQUIRED}
     */
    @ExceptionHandler(TenantRequiredException.class)
    public ResponseEntity<ProblemDetail> handleTenantRequired(TenantRequiredException exception) {
        return problem(HttpStatus.FORBIDDEN, "TENANT_REQUIRED", exception.getMessage());
    }

    @ExceptionHandler(WebExchangeBindException.class)
    public ResponseEntity<ProblemDetail> handleValidation(WebExchangeBindException exception) {
        ProblemDetail problem = createProblem(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                "La requête contient des champs invalides");
        List<Map<String, Object>> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(this::mapFieldError)
                .toList();
        problem.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(problem);
    }

    /**
     * Corps malformé ou paramètre de requête illisible.
     *
     * @param exception erreur d'entrée
     * @return {@code 400} {@code INVALID_REQUEST}
     */
    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<ProblemDetail> handleInput(ServerWebInputException exception) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", exception.getReason());
    }

    /**
     * Critère rejeté par la couche R2DBC : colonne absente ou type incompatible.
     *
     * <p>Traité comme une requête client invalide, non comme une panne.
     *
     * @param exception erreur de la couche d'accès aux données
     * @return {@code 400} {@code INVALID_QUERY}
     */
    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ResponseEntity<ProblemDetail> handleInvalidCriteria(InvalidDataAccessApiUsageException exception) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_QUERY",
                exception.getMostSpecificCause().getMessage());
    }

    private Map<String, Object> mapFieldError(FieldError error) {
        return Map.of(
                "field", error.getField(),
                "message", error.getDefaultMessage() == null ? "Valeur invalide" : error.getDefaultMessage());
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String detail) {
        return ResponseEntity.status(status).body(createProblem(status, code, detail));
    }

    private ProblemDetail createProblem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("code", code);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
