package com.axia.starter.export;

import com.axia.starter.exceptions.ExportException;
import com.axia.starter.exceptions.ExportLimitExceededException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PoiExporterTest {

    @Test
    void exportsAnnotatedColumnsInAnnotationOrder() throws Exception {
        PoiExporter<AnnotatedRow> exporter = new PoiExporter<>(AnnotatedRow.class);
        AnnotatedRow row = sampleRow();

        byte[] bytes = exporter.export(List.of(row));

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheet("Export");
            assertNotNull(sheet);
            assertEquals(List.of("Amount", "Name", "Active", "Created", "Time", "Quantity", "Formula", "Misc"),
                    headers(sheet.getRow(0)));
            assertEquals(8, sheet.getRow(0).getLastCellNum());
        }
    }

    @Test
    void writesSupportedValueTypesAndLeavesNullEntitiesBlank() throws Exception {
        PoiExporter<AnnotatedRow> exporter = new PoiExporter<>(AnnotatedRow.class);

        byte[] bytes = exporter.export(Arrays.asList(sampleRow(), null));

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Row data = workbook.getSheet("Export").getRow(1);
            Row blank = workbook.getSheet("Export").getRow(2);

            assertEquals(CellType.STRING, data.getCell(0).getCellType());
            assertEquals("12.50", data.getCell(0).getStringCellValue());
            assertEquals("Ada", data.getCell(1).getStringCellValue());
            assertEquals(true, data.getCell(2).getBooleanCellValue());
            assertTrue(DateUtil.isCellDateFormatted(data.getCell(3)));
            assertEquals("10:15:30", data.getCell(4).getStringCellValue());
            assertEquals(3.0, data.getCell(5).getNumericCellValue());
            assertEquals("=SUM(A1:A2)", data.getCell(6).getStringCellValue());
            assertEquals("custom", data.getCell(7).getStringCellValue());
            for (int index = 0; index < 8; index++) {
                assertEquals(CellType.BLANK, blank.getCell(index).getCellType());
            }
        }
    }

    @Test
    void doesNotInterpretTextValuesAsExcelFormulas() throws Exception {
        PoiExporter<AnnotatedRow> exporter = new PoiExporter<>(AnnotatedRow.class);
        AnnotatedRow row = new AnnotatedRow(
                BigDecimal.ONE, "=1+1", Boolean.FALSE,
                LocalDateTime.of(2026, 1, 2, 3, 4, 5), LocalTime.NOON, 1,
                "@SUM(A1)", "text");

        byte[] bytes = exporter.export(List.of(row));

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Cell formulaLookingCell = workbook.getSheet("Export").getRow(1).getCell(1);
            Cell formulaLookingAnnotation = workbook.getSheet("Export").getRow(1).getCell(6);

            assertEquals(CellType.STRING, formulaLookingCell.getCellType());
            assertEquals(CellType.STRING, formulaLookingAnnotation.getCellType());
            assertEquals("=1+1", formulaLookingCell.getStringCellValue());
        }
    }

    @Test
    void exportsBigIntegerAsTextAndOtherNumbersAsNumeric() throws Exception {
        PoiExporter<NumberRow> exporter = new PoiExporter<>(NumberRow.class);
        NumberRow row = new NumberRow(new BigInteger("12345678901234567890"), 42, 4.5d);

        byte[] bytes = exporter.export(List.of(row));

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Row data = workbook.getSheet("Export").getRow(1);
            assertEquals(CellType.STRING, data.getCell(0).getCellType());
            assertEquals("12345678901234567890", data.getCell(0).getStringCellValue());
            assertEquals(CellType.NUMERIC, data.getCell(1).getCellType());
            assertEquals(42.0, data.getCell(1).getNumericCellValue());
            assertEquals(4.5, data.getCell(2).getNumericCellValue());
        }
    }

    @Test
    void canIncludeUnannotatedFieldsExplicitly() throws Exception {
        PoiExporter<AnnotatedRow> exporter = new PoiExporter<>(
                AnnotatedRow.class, "All", false, 10, true);

        byte[] bytes = exporter.export(List.of(sampleRow()));

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            List<String> headers = headers(workbook.getSheet("All").getRow(0));

            assertTrue(headers.contains("ignored"));
            assertTrue(headers.contains("secret"));
        }
    }

    @Test
    void rejectsClassesWithoutExportableColumnsUnlessUnannotatedFieldsAreEnabled() {
        assertThrows(ExportException.class, () -> new PoiExporter<>(UnannotatedRow.class));
        assertDoesNotThrow(() -> new PoiExporter<>(
                UnannotatedRow.class, "Unannotated", false, 10, true));
    }

    @Test
    void enforcesMaximumRowsBeforeCreatingAWorkbook() {
        PoiExporter<AnnotatedRow> exporter = new PoiExporter<>(AnnotatedRow.class, "Export", false, 1, false);

        ExportLimitExceededException exception = assertThrows(ExportLimitExceededException.class,
                () -> exporter.export(List.of(sampleRow(), sampleRow())));

        assertEquals(1, exception.getMaximumRows());
        assertEquals(2, exception.getActualRows());
    }

    @Test
    void rejectsNullInputAndInvalidConfiguration() {
        PoiExporter<AnnotatedRow> exporter = new PoiExporter<>(AnnotatedRow.class);

        assertThrows(ExportException.class, () -> exporter.export(null));
        assertThrows(IllegalArgumentException.class,
                () -> new PoiExporter<>(null, "Export", false, 10, false));
        assertThrows(IllegalArgumentException.class,
                () -> new PoiExporter<>(AnnotatedRow.class, " ", false, 10, false));
        assertThrows(IllegalArgumentException.class,
                () -> new PoiExporter<>(AnnotatedRow.class, "Export", false, 0, false));
    }

    @Test
    void reportsConfiguredMaximumRows() {
        PoiExporter<AnnotatedRow> exporter = new PoiExporter<>(
                AnnotatedRow.class, "Export", false, 42, false);

        assertEquals(42, exporter.getMaximumRows());
    }

    @Test
    void writesEverySupportedDateAndTimeType() throws Exception {
        PoiExporter<DateRow> exporter = new PoiExporter<>(DateRow.class);
        DateRow row = new DateRow(
                java.util.Date.from(java.time.Instant.parse("2026-01-02T03:04:05Z")),
                java.time.LocalDate.of(2026, 1, 2),
                java.time.LocalDateTime.of(2026, 1, 2, 3, 4, 5),
                java.time.Instant.parse("2026-01-02T03:04:05Z"),
                java.time.OffsetDateTime.of(
                        java.time.LocalDateTime.of(2026, 1, 2, 3, 4, 5),
                        java.time.ZoneOffset.UTC),
                java.time.ZonedDateTime.of(
                        java.time.LocalDateTime.of(2026, 1, 2, 3, 4, 5),
                        java.time.ZoneOffset.UTC));

        byte[] bytes = exporter.export(List.of(row));

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Row data = workbook.getSheet("Export").getRow(1);
            for (int index = 0; index < 6; index++) {
                Cell cell = data.getCell(index);
                assertTrue(DateUtil.isCellDateFormatted(cell),
                        "cell " + index + " should be date formatted");
            }
        }
    }

    @Test
    void rendersUnknownObjectTypesViaToString() throws Exception {
        PoiExporter<CustomRow> exporter = new PoiExporter<>(CustomRow.class);
        CustomRow row = new CustomRow(new CustomValue("rendered"));

        byte[] bytes = exporter.export(List.of(row));

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Cell cell = workbook.getSheet("Export").getRow(1).getCell(0);
            assertEquals(CellType.STRING, cell.getCellType());
            assertEquals("rendered", cell.getStringCellValue());
        }
    }

    @Test
    void streamingExporterProducesReadableWorkbook() throws Exception {
        PoiExporter<AnnotatedRow> exporter = new PoiExporter<>(AnnotatedRow.class, "Stream", true, 10, false);

        byte[] bytes = exporter.export(List.of(sampleRow()));

        assertTrue(bytes.length > 0);
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertEquals("Ada", workbook.getSheet("Stream").getRow(1).getCell(1).getStringCellValue());
        }
    }

    @Test
    void exportsAnEmptyListWithHeadersOnly() throws Exception {
        byte[] bytes = new PoiExporter<>(AnnotatedRow.class).export(List.of());

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertEquals(0, workbook.getSheet("Export").getLastRowNum());
            assertEquals(8, workbook.getSheet("Export").getRow(0).getLastCellNum());
        }
    }

    @Test
    void ignoresStaticAndTransientAnnotatedFields() throws Exception {
        byte[] bytes = new PoiExporter<>(AnnotatedRow.class).export(List.of(sampleRow()));

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            List<String> headers = headers(workbook.getSheet("Export").getRow(0));

            assertFalse(headers.contains("staticValue"));
            assertFalse(headers.contains("transientValue"));
        }
    }

    private static AnnotatedRow sampleRow() {
        return new AnnotatedRow(
                new BigDecimal("12.50"),
                "Ada",
                true,
                LocalDateTime.of(2026, 1, 2, 3, 4, 5),
                LocalTime.of(10, 15, 30),
                3,
                "=SUM(A1:A2)",
                "custom");
    }

    private static List<String> headers(Row row) {
        return java.util.stream.IntStream.range(0, row.getLastCellNum())
                .mapToObj(row::getCell)
                .map(Cell::getStringCellValue)
                .toList();
    }

    private static final class AnnotatedRow {
        @ExcelColumn(name = "Amount", order = 1)
        private final BigDecimal amount;
        @ExcelColumn(name = "Name", order = 2)
        private final String name;
        @ExcelColumn(name = "Active", order = 3)
        private final Boolean active;
        @ExcelColumn(name = "Created", order = 4)
        private final LocalDateTime created;
        @ExcelColumn(name = "Time", order = 5)
        private final LocalTime time;
        @ExcelColumn(name = "Quantity", order = 6)
        private final Integer quantity;
        @ExcelColumn(name = "Formula", order = 7)
        private final String formula;
        @ExcelColumn(name = "Misc", order = 8)
        private final Object misc;
        private final String ignored;
        private final String secret;
        @ExcelColumn
        private static final String staticValue = "static";
        @ExcelColumn
        private transient final String transientValue = "transient";

        private AnnotatedRow(BigDecimal amount, String name, Boolean active,
                              LocalDateTime created, LocalTime time, Integer quantity,
                              String formula, Object misc) {
            this.amount = amount;
            this.name = name;
            this.active = active;
            this.created = created;
            this.time = time;
            this.quantity = quantity;
            this.formula = formula;
            this.misc = misc;
            this.ignored = "ignored";
            this.secret = "secret";
        }
    }

    private static final class NumberRow {
        @ExcelColumn(order = 1)
        private final BigInteger bigInteger;
        @ExcelColumn(order = 2)
        private final Integer integer;
        @ExcelColumn(order = 3)
        private final Double decimal;

        private NumberRow(BigInteger bigInteger, Integer integer, Double decimal) {
            this.bigInteger = bigInteger;
            this.integer = integer;
            this.decimal = decimal;
        }
    }

    private static final class UnannotatedRow {
        private final String value = "value";
    }

    private static final class DateRow {
        @ExcelColumn(name = "UtilDate", order = 1)
        private final java.util.Date utilDate;
        @ExcelColumn(name = "LocalDate", order = 2)
        private final java.time.LocalDate localDate;
        @ExcelColumn(name = "LocalDateTime", order = 3)
        private final java.time.LocalDateTime localDateTime;
        @ExcelColumn(name = "Instant", order = 4)
        private final java.time.Instant instant;
        @ExcelColumn(name = "OffsetDateTime", order = 5)
        private final java.time.OffsetDateTime offsetDateTime;
        @ExcelColumn(name = "ZonedDateTime", order = 6)
        private final java.time.ZonedDateTime zonedDateTime;

        private DateRow(java.util.Date utilDate, java.time.LocalDate localDate,
                        java.time.LocalDateTime localDateTime, java.time.Instant instant,
                        java.time.OffsetDateTime offsetDateTime, java.time.ZonedDateTime zonedDateTime) {
            this.utilDate = utilDate;
            this.localDate = localDate;
            this.localDateTime = localDateTime;
            this.instant = instant;
            this.offsetDateTime = offsetDateTime;
            this.zonedDateTime = zonedDateTime;
        }
    }

    private static final class CustomRow {
        @ExcelColumn(name = "Custom", order = 1)
        private final CustomValue value;

        private CustomRow(CustomValue value) {
            this.value = value;
        }
    }

    private static final class CustomValue {
        private final String text;

        private CustomValue(String text) {
            this.text = text;
        }

        @Override
        public String toString() {
            return text;
        }
    }
}
