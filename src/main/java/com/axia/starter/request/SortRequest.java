package com.axia.starter.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Sort;

/**
 * Un critère de tri : une propriété et un sens.
 *
 * <p>Le champ est validé contre la liste blanche de champs triables du
 * contrôleur, puis appliqué en fin de tri par le champ de stabilité.
 */
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class SortRequest {

    /**
     * Propriété Java sur laquelle trier.
     */
    @NotBlank
    private String field;

    /**
     * Sens du tri.
     */
    @NotNull
    @Builder.Default
    private Sort.Direction direction = Sort.Direction.ASC;
}
