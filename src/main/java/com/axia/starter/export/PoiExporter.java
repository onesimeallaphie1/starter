package com.axia.starter.export;

import com.axia.starter.exceptions.ExportException;
import com.axia.starter.exceptions.ExportLimitExceededException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

/**
 * Export d'un liste de DTO vers un classeur Excel.
 *
 * <p>Les colonnes sont tirées des champs annotés {@link ExcelColumn}, parcourus
 * des classes filles vers les classes mères, puis triées par {@code order} puis
 * par nom. Les champs non annotés ne sont exportés que si le constructeur complet
 * est utilisé.
 *
 * @param <D> type de DTO exporté
 */
public class PoiExporter<D> implements LimitedExporter<D> {

    /** Plafond de lignes appliqué quand le constructeur court est utilisé. */
    public static final int DEFAULT_MAX_ROWS = 10_000;

    private static final int COLUMN_WIDTH = 20;

    private final Class<D> entityClass;
    private final String sheetName;
    private final boolean useStreaming;
    private final int maximumRows;
    private final List<ColumnInfo> columns;

    /**
     * Exporteur par défaut : feuille {@code Export}, mode non streamé, colonnes
     * annotées uniquement, {@link #DEFAULT_MAX_ROWS} lignes au plus.
     *
     * @param entityClass classe des DTO exportés
     */
    public PoiExporter(Class<D> entityClass) {
        this(entityClass, "Export", false, DEFAULT_MAX_ROWS, false);
    }

    /**
     * Exporteur paramétré.
     *
     * @param entityClass              classe des DTO exportés, non nulle
     * @param sheetName                nom de la feuille, non vide
     * @param useStreaming             {@code true} pour un classeur SXSSF, plus économe
     *                                 en mémoire sur de gros volumes
     * @param maximumRows              nombre maximal de lignes exportables, positif
     * @param includeUnannotatedFields {@code true} pour exporter aussi les champs
     *                                 sans {@link ExcelColumn}
     * @throws IllegalArgumentException si un argument viole les règles ci-dessus,
     *                                  ou si aucune colonne exportable n'est trouvée
     */
    public PoiExporter(Class<D> entityClass,
                       String sheetName,
                       boolean useStreaming,
                       int maximumRows,
                       boolean includeUnannotatedFields) {
        if (entityClass == null) {
            throw new IllegalArgumentException("La classe exportée ne peut pas être null");
        }
        if (sheetName == null || sheetName.isBlank()) {
            throw new IllegalArgumentException("Le nom de la feuille ne peut pas être vide");
        }
        if (maximumRows < 1) {
            throw new IllegalArgumentException("La limite d'export doit être positive");
        }
        this.entityClass = entityClass;
        this.sheetName = sheetName;
        this.useStreaming = useStreaming;
        this.maximumRows = maximumRows;
        this.columns = resolveColumns(includeUnannotatedFields);
    }

    @Override
    public int getMaximumRows() {
        return maximumRows;
    }

    @Override
    public byte[] export(List<D> entities) {
        if (entities == null) {
            throw new ExportException("La liste exportée ne peut pas être null");
        }
        if (entities.size() > maximumRows) {
            throw new ExportLimitExceededException(maximumRows, entities.size());
        }

        try (Workbook workbook = createWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(sheetName);
            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("yyyy-mm-dd hh:mm:ss"));

            Row header = sheet.createRow(0);
            for (int index = 0; index < columns.size(); index++) {
                ColumnInfo column = columns.get(index);
                Cell cell = header.createCell(index);
                cell.setCellValue(column.name());
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(index, COLUMN_WIDTH * 256);
            }

            int rowIndex = 1;
            for (D entity : entities) {
                Row row = sheet.createRow(rowIndex++);
                for (int columnIndex = 0; columnIndex < columns.size(); columnIndex++) {
                    Cell cell = row.createCell(columnIndex);
                    setCellValue(cell, columns.get(columnIndex).value(entity), dateStyle);
                }
            }

            workbook.write(output);
            return output.toByteArray();
        } catch (ExportException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw new ExportException("Erreur lors de la génération du fichier Excel", exception);
        }
    }

    private Workbook createWorkbook() {
        return useStreaming ? new SXSSFWorkbook(100) : new XSSFWorkbook();
    }

    private CellStyle createHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private void setCellValue(Cell cell, Object value, CellStyle dateStyle) {
        switch (value) {
            case null -> cell.setBlank();
            case String text -> cell.setCellValue(text);
            case BigDecimal number -> cell.setCellValue(number.toPlainString());
            case BigInteger number -> cell.setCellValue(number.toString());
            case Boolean bool -> cell.setCellValue(bool);
            case Date date -> setDateValue(cell, date, dateStyle);
            case LocalDate date -> setDateValue(cell, java.sql.Date.valueOf(date), dateStyle);
            case LocalDateTime dateTime -> setDateValue(cell, java.sql.Timestamp.valueOf(dateTime), dateStyle);
            case Instant instant -> setDateValue(cell, Date.from(instant), dateStyle);
            case OffsetDateTime dateTime -> setDateValue(cell, Date.from(dateTime.toInstant()), dateStyle);
            case ZonedDateTime dateTime -> setDateValue(cell, Date.from(dateTime.toInstant()), dateStyle);
            case LocalTime time -> cell.setCellValue(time.toString());
            case Number number -> cell.setCellValue(number.doubleValue());
            default -> cell.setCellValue(value.toString());
        }
    }

    private void setDateValue(Cell cell, Date date, CellStyle dateStyle) {
        cell.setCellValue(date);
        cell.setCellStyle(dateStyle);
    }

    private List<ColumnInfo> resolveColumns(boolean includeUnannotatedFields) {
        List<ColumnInfo> resolved = new ArrayList<>();
        for (Class<?> type = entityClass; type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.isSynthetic() || java.lang.reflect.Modifier.isStatic(field.getModifiers())
                        || java.lang.reflect.Modifier.isTransient(field.getModifiers())) {
                    continue;
                }
                ExcelColumn annotation = field.getAnnotation(ExcelColumn.class);
                if (annotation == null && !includeUnannotatedFields) {
                    continue;
                }
                if (!field.trySetAccessible()) {
                    throw new ExportException("Impossible d'accéder au champ exportable " + field.getName());
                }
                String name = annotation == null || annotation.name().isBlank()
                        ? field.getName()
                        : annotation.name();
                int order = annotation == null ? Integer.MAX_VALUE : annotation.order();
                resolved.add(new ColumnInfo(name, order, field));
            }
        }
        if (resolved.isEmpty()) {
            throw new ExportException(
                    "Aucune colonne exportable trouvée sur " + entityClass.getName()
                            + ". Annotez les champs avec @ExcelColumn ou activez les champs non annotés");
        }
        resolved.sort(Comparator.comparingInt(ColumnInfo::order).thenComparing(ColumnInfo::name));
        return List.copyOf(resolved);
    }

    private record ColumnInfo(String name, int order, Field field) {

        Object value(Object entity) {
            if (entity == null) {
                return null;
            }
            try {
                return field.get(entity);
            } catch (IllegalAccessException exception) {
                throw new ExportException("Impossible de lire le champ " + field.getName(), exception);
            }
        }
    }
}
