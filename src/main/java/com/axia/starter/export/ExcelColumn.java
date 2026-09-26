package com.axia.starter.export;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Déclare qu'un champ est exportable et fixe sa position dans la feuille.
 *
 * <p>Sans cette annotation, le champ est ignoré par
 * {@link PoiExporter}. L'ordre d'export est croissant par {@link #order()}, puis
 * alphabétique par {@link #name()} : à {@code order} égal, l'ordre alphabétique
 * tranche, ce qui rend la sortie déterministe mais indépendante de l'ordre de
 * déclaration des champs.
 *
 * <pre>{@code
 * public class UserDto {
 *     @ExcelColumn(name = "Nom", order = 1)
 *     private String name;
 * }
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface ExcelColumn {

    /**
     * En-tête de colonne. Vide ou absent : le nom du champ est utilisé.
     *
     * @return le libellé affiché
     */
    String name() default "";

    /**
     * Rang de tri de la colonne, croissant.
     *
     * @return l'ordre de la colonne
     */
    int order() default 0;
}
