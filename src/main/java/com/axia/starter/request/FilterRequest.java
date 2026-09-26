package com.axia.starter.request;

import com.axia.starter.enums.SearchOperator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Une condition de filtre : un champ, un opérateur et sa valeur.
 *
 * <p>Le champ est un nom de <em>propriété Java</em> de l'entité, jamais un nom de
 * colonne SQL. Il est validé deux fois : par la liste blanche de
 * {@link FilterPolicy} à l'entrée, puis par le contrôle de format du constructeur
 * de critères, qui refuse tout caractère autre que alphabétique, numérique et
 * tiret bas.
 *
 * <p>La valeur dépend de l'opérateur : {@code value} pour les comparaisons,
 * {@code values} pour {@code in} / {@code notIn} et pour la-borne de
 * {@code between}, qui accepte aussi {@code value} + {@code secondValue}.
 */
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class FilterRequest {

    /**
     * Propriété Java sur laquelle filtrer.
     */
    @NotBlank
    private String field;

    /**
     * Opérateur appliqué au champ.
     */
    @NotNull
    private SearchOperator operation;

    /**
     * Valeur de comparaison, ou borne basse pour {@code between}.
     */
    private Object value;

    /**
     * Borne haute de {@code between}, si {@code value} a été utilisé.
     */
    private Object secondValue;

    /**
     * Valeurs de {@code in} / {@code notIn}, ou les deux bornes de {@code between}.
     */
    @Size(max = 100)
    private List<Object> values;
}
