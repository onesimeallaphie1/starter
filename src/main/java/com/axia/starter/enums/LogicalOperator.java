package com.axia.starter.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Opérateur logique d'un groupe de filtres.
 *
 * <p>Sérialisé en minuscules ({@code and}, {@code or}) et désérialisé sans
 * distinction de casse.
 */
public enum LogicalOperator {

    /** Toutes les conditions et sous-groupes du niveau doivent être vraies. */
    AND,

    /** Au moins une condition ou sous-groupe du niveau doit être vrai. */
    OR;

    /**
     * Convertit une valeur JSON en opérateur.
     *
     * @param value nom de l'opérateur, sans distinction de casse
     * @return l'opérateur correspondant, ou {@code null} si {@code value} est {@code null}
     * @throws IllegalArgumentException si l'opérateur n'existe pas
     */
    @JsonCreator
    public static LogicalOperator fromValue(String value) {
        if (value == null) {
            return null;
        }
        for (LogicalOperator operator : values()) {
            if (operator.name().equalsIgnoreCase(value)) {
                return operator;
            }
        }
        throw new IllegalArgumentException("Opérateur logique non supporté : " + value);
    }

    /**
     * Valeur JSON de l'opérateur, en minuscules.
     *
     * @return la valeur sérialisée en JSON
     */
    @JsonValue
    public String value() {
        return name().toLowerCase();
    }
}
