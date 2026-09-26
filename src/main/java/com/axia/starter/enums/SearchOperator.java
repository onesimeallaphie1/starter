package com.axia.starter.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Opérateur d'un filtre JSON.
 *
 * <p>Sérialisé en CamelCase court ({@code eq}, {@code startsWith}, {@code notIn}…)
 * et désérialisé de façon tolérante : le nom Java complet
 * ({@code NOT_EQUALS}) est aussi accepté, sans distinction de casse.
 *
 * <p>Les valeurs textuelles par défaut de {@code EQUALS} et {@code NOT_EQUALS}
 * traduisent une valeur {@code null} en {@code IS NULL} et
 * {@code IS NOT NULL}.
 */
public enum SearchOperator {

    /** Égalité ; une valeur {@code null} devient {@code IS NULL}. */
    EQUALS("eq"),

    /** Différence ; une valeur {@code null} devient {@code IS NOT NULL}. */
    NOT_EQUALS("neq"),

    /** Contient, insensible à la casse. Les jokers sont échappés. */
    LIKE("like"),

    /** Commence par, insensible à la casse. */
    STARTS_WITH("startsWith"),

    /** Finit par, insensible à la casse. */
    ENDS_WITH("endsWith"),

    /** Ne contient pas, insensible à la casse. */
    NOT_LIKE("notLike"),

    /** Strictement supérieur. */
    GREATER_THAN("gt"),

    /** Supérieur ou égal. */
    GREATER_THAN_OR_EQUAL("gte"),

    /** Strictement inférieur. */
    LESS_THAN("lt"),

    /** Inférieur ou égal. */
    LESS_THAN_OR_EQUAL("lte"),

    /** Appartenance à une liste de valeurs. */
    IN("in"),

    /** Non-appartenance à une liste de valeurs. */
    NOT_IN("notIn"),

    /** Test de nullité. */
    IS_NULL("isNull"),

    /** Test de non-nullité. */
    IS_NOT_NULL("isNotNull"),

    /** Intervalle inclusif ; accepte {@code value}/{@code secondValue} ou deux {@code values}. */
    BETWEEN("between");

    private final String value;

    SearchOperator(String value) {
        this.value = value;
    }

    /**
     * Convertit une valeur JSON en opérateur.
     *
     * @param value nom court ou nom Java, sans distinction de casse
     * @return l'opérateur correspondant, ou {@code null} si {@code value} est {@code null}
     * @throws IllegalArgumentException si l'opérateur n'existe pas
     */
    @JsonCreator
    public static SearchOperator fromValue(String value) {
        if (value == null) {
            return null;
        }
        for (SearchOperator operator : values()) {
            if (operator.value.equalsIgnoreCase(value) || operator.name().equalsIgnoreCase(value)) {
                return operator;
            }
        }
        throw new IllegalArgumentException("Opérateur non supporté : " + value);
    }

    /**
     * Valeur JSON de l'opérateur.
     *
     * @return la valeur sérialisée en JSON
     */
    @JsonValue
    public String value() {
        return value;
    }
}
