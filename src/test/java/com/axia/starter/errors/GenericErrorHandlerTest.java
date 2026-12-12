package com.axia.starter.errors;

import com.axia.starter.exceptions.ExportException;
import com.axia.starter.exceptions.ExportLimitExceededException;
import com.axia.starter.exceptions.ExportNotConfiguredException;
import com.axia.starter.exceptions.InvalidFilterException;
import com.axia.starter.exceptions.ListLimitExceededException;
import com.axia.starter.exceptions.ResourceNotFoundException;
import com.axia.starter.exceptions.SpecificationException;
import com.axia.starter.request.ResourceQuery;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebInputException;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GenericErrorHandlerTest {

    private final GenericErrorHandler handler = new GenericErrorHandler();

    @Test
    void mapsAMissingTenantToForbidden() {
        ResponseEntity<ProblemDetail> response = handler.handleTenantRequired(
                new com.axia.starter.exceptions.TenantRequiredException());

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertEquals("TENANT_REQUIRED", response.getBody().getProperties().get("code"));
    }

    @Test
    void mapsNotFoundToProblemDetail() {
        ResponseEntity<ProblemDetail> response = handler.handleNotFound(
                new ResourceNotFoundException("missing"));

        assertProblem(response, HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "missing");
    }

    @Test
    void mapsSpecificationAndFilterFailuresToBadRequest() {
        ResponseEntity<ProblemDetail> specification = handler.handleSpecification(
                new SpecificationException("invalid specification"));
        ResponseEntity<ProblemDetail> filter = handler.handleSpecification(
                new InvalidFilterException("invalid filter"));

        assertProblem(specification, HttpStatus.BAD_REQUEST, "INVALID_QUERY", "invalid specification");
        assertProblem(filter, HttpStatus.BAD_REQUEST, "INVALID_QUERY", "invalid filter");
    }

    @Test
    void mapsExportFailuresToSpecificStatuses() {
        ResponseEntity<ProblemDetail> tooLarge = handler.handleExportLimit(
                new ExportLimitExceededException(10, 11));
        ResponseEntity<ProblemDetail> missing = handler.handleMissingExporter(
                new ExportNotConfiguredException());
        ResponseEntity<ProblemDetail> failed = handler.handleExport(new ExportException("broken"));
        ResponseEntity<ProblemDetail> listTooLarge = handler.handleListLimit(
                new ListLimitExceededException(50));

        assertProblem(tooLarge, HttpStatus.BAD_REQUEST, "EXPORT_LIMIT_EXCEEDED",
                "L'export est limité à 10 lignes, mais 11 ont été sélectionnées");
        assertProblem(missing, HttpStatus.NOT_IMPLEMENTED, "EXPORT_NOT_CONFIGURED",
                "Aucun exporteur n'est configuré pour ce service");
        assertProblem(failed, HttpStatus.INTERNAL_SERVER_ERROR, "EXPORT_FAILED", "broken");
        assertProblem(listTooLarge, HttpStatus.BAD_REQUEST, "LIST_LIMIT_EXCEEDED",
                "La liste est limitée à 50 éléments. Utilisez l'endpoint de pagination.");
    }

    @Test
    void mapsInputFailuresToBadRequest() {
        ResponseEntity<ProblemDetail> response = handler.handleInput(
                new ServerWebInputException("malformed body"));

        assertProblem(response, HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "malformed body");
    }

    @Test
    void mapsRejectedCriteriaToBadRequest() {
        ResponseEntity<ProblemDetail> response = handler.handleInvalidCriteria(
                new InvalidDataAccessApiUsageException("column \"secret\" does not exist"));

        assertProblem(response, HttpStatus.BAD_REQUEST, "INVALID_QUERY",
                "column \"secret\" does not exist");
    }

    @Test
    void exposesTheRootCauseOfRejectedCriteria() {
        InvalidDataAccessApiUsageException exception = new InvalidDataAccessApiUsageException(
                "wrapper", new IllegalArgumentException("valeur de type incorrecte"));

        ResponseEntity<ProblemDetail> response = handler.handleInvalidCriteria(exception);

        assertProblem(response, HttpStatus.BAD_REQUEST, "INVALID_QUERY",
                "valeur de type incorrecte");
    }

    @Test
    void exposesDetailWhenRejectedCriteriaHasNoCause() {
        InvalidDataAccessApiUsageException exception = new InvalidDataAccessApiUsageException("bare message");

        ResponseEntity<ProblemDetail> response = handler.handleInvalidCriteria(exception);

        assertProblem(response, HttpStatus.BAD_REQUEST, "INVALID_QUERY", "bare message");
    }

    @Test
    void mapsBindingErrorsAndKeepsFieldMessages() throws Exception {
        Method method = ValidationEndpoint.class.getDeclaredMethod("accept", ResourceQuery.class);
        MethodParameter parameter = new MethodParameter(method, 0);
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(
                new ResourceQuery(), "resourceQuery");
        bindingResult.rejectValue("pagination.size", "Min", "doit être positif");
        bindingResult.rejectValue("query", "Size", "doit être court");
        WebExchangeBindException exception = new WebExchangeBindException(parameter, bindingResult);

        ResponseEntity<ProblemDetail> response = handler.handleValidation(exception);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        ProblemDetail problem = response.getBody();
        assertNotNull(problem);
        assertEquals("VALIDATION_ERROR", problem.getProperties().get("code"));
        assertEquals("La requête contient des champs invalides", problem.getDetail());
        List<?> errors = (List<?>) problem.getProperties().get("errors");
        assertEquals(2, errors.size());
        Map<?, ?> firstError = (Map<?, ?>) errors.get(0);
        assertEquals("pagination.size", firstError.get("field"));
        assertEquals("doit être positif", firstError.get("message"));
        assertTrue(problem.getProperties().get("timestamp") instanceof Instant);
    }

    private static void assertProblem(ResponseEntity<ProblemDetail> response,
                                       HttpStatus status,
                                       String code,
                                       String detail) {
        assertEquals(status, response.getStatusCode());
        ProblemDetail problem = response.getBody();
        assertNotNull(problem);
        assertEquals(status.getReasonPhrase(), problem.getTitle());
        assertEquals(detail, problem.getDetail());
        assertEquals(code, problem.getProperties().get("code"));
        assertInstanceOf(Instant.class, problem.getProperties().get("timestamp"));
    }

    private static final class ValidationEndpoint {
        private void accept(ResourceQuery query) {
        }
    }
}
