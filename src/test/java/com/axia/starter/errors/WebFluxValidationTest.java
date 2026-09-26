package com.axia.starter.errors;

import com.axia.starter.request.ResourceQuery;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebFluxValidationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void returnsValidationProblemForInvalidNestedPagination() throws Exception {
        WebTestClient client = client();
        String response = client.post()
                .uri("/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"pagination\":{\"page\":-1,\"size\":0,\"sort\":null}}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(String.class)
                .returnResult().getResponseBody();

        JsonNode problem = objectMapper.readTree(response);
        assertEquals("VALIDATION_ERROR", problem.path("code").asText());
        assertTrue(problem.path("timestamp").isMissingNode() == false);
        List<String> fields = new ArrayList<>();
        problem.path("errors").forEach(error -> fields.add(error.path("field").asText()));
        assertTrue(fields.contains("pagination.page"));
        assertTrue(fields.contains("pagination.size"));
        assertTrue(fields.contains("pagination.sort"));
    }

    @Test
    void acceptsAValidResourceQuery() {
        client().post()
                .uri("/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"query\":\"Ada\",\"pagination\":{\"page\":0,\"size\":20}}")
                .exchange()
                .expectStatus().isOk()
                .expectBody().isEmpty();
    }

    private WebTestClient client() {
        return WebTestClient.bindToController(new ValidationEndpoint())
                .controllerAdvice(new GenericErrorHandler())
                .build();
    }

    @RestController
    private static final class ValidationEndpoint {

        @PostMapping("/validate")
        Mono<ResponseEntity<Void>> accept(@Valid @RequestBody ResourceQuery resourceQuery) {
            return Mono.just(ResponseEntity.ok().build());
        }
    }
}
