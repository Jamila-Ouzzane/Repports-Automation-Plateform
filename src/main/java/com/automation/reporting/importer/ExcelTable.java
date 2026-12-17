package com.automation.reporting.importer;

import com.automation.reporting.data.Shift;
import com.automation.reporting.importer.ImportMappingProperties.FileMapping;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

/**
 * Reads a sheet whose first row holds the column headers, using the configured
 * column mapping. Checks the file format and the required columns, then gives
 * each non-empty row to the caller as a {@link RowValues}.
 */
final class ExcelTable {

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT));

    private final FileMapping mapping;
    private final Map<String, Integer> columnIndex;
    private final DataFormatter formatter = new DataFormatter(Locale.FRANCE);

    private ExcelTable(FileMapping mapping, Map<String, Integer> columnIndex) {
        this.mapping = mapping;
        this.columnIndex = columnIndex;
    }

    /**
     * @param fileErrors problems that prevent reading the rows at all (format, sheet, missing columns)
     * @param emptyRows  number of completely empty rows that were skipped
     */
    record Outcome(List<ImportIssue> fileErrors, int emptyRows) {
        static Outcome failed(ImportIssue... errors) {
            return new Outcome(List.of(errors), 0);
        }
    }

    /** Reads the file and calls {@code rowHandler} for each non-empty row. */
    static Outcome read(byte[] content, FileMapping mapping, List<String> fields, Consumer<RowValues> rowHandler) {
        Workbook workbook;
        try {
            workbook = WorkbookFactory.create(new ByteArrayInputStream(content));
        } catch (Exception e) {
            // Any failure here means the content is not a readable Excel workbook
            return Outcome.failed(ImportIssue.file("Le fichier n'est pas un fichier Excel valide (.xlsx)."));
        }
        try (workbook) {
            return read(workbook, mapping, fields, rowHandler);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Outcome read(Workbook workbook, FileMapping mapping, List<String> fields,
                                Consumer<RowValues> rowHandler) {
        Sheet sheet = workbook.getSheet(mapping.sheet());
        if (sheet == null && workbook.getNumberOfSheets() == 1) {
            sheet = workbook.getSheetAt(0);
        }
        if (sheet == null) {
            return Outcome.failed(ImportIssue.file(
                    "Le fichier est invalide : feuille « " + mapping.sheet() + " » introuvable."));
        }
        Row header = sheet.getRow(sheet.getFirstRowNum());
        if (header == null) {
            return Outcome.failed(ImportIssue.file("Le fichier est invalide : la feuille est vide."));
        }

        DataFormatter formatter = new DataFormatter();
        Map<String, Integer> headerPositions = new HashMap<>();
        for (Cell cell : header) {
            String name = formatter.formatCellValue(cell).trim().toLowerCase(Locale.ROOT);
            if (!name.isEmpty()) {
                headerPositions.putIfAbsent(name, cell.getColumnIndex());
            }
        }

        List<ImportIssue> missing = new ArrayList<>();
        Map<String, Integer> columnIndex = new HashMap<>();
        for (String field : fields) {
            String column = mapping.column(field);
            Integer index = headerPositions.get(column.trim().toLowerCase(Locale.ROOT));
            if (index == null) {
                missing.add(new ImportIssue(1, column,
                        "Le fichier est invalide : colonne " + column + " manquante."));
            } else {
                columnIndex.put(field, index);
            }
        }
        if (!missing.isEmpty()) {
            return new Outcome(missing, 0);
        }

        ExcelTable table = new ExcelTable(mapping, columnIndex);
        int emptyRows = 0;
        for (int r = header.getRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (table.isEmpty(row)) {
                emptyRows++;
                continue;
            }
            rowHandler.accept(table.new RowValues(row));
        }
        return new Outcome(List.of(), emptyRows);
    }

    private boolean isEmpty(Row row) {
        if (row == null) {
            return true;
        }
        for (int index : columnIndex.values()) {
            Cell cell = row.getCell(index);
            if (cell != null && !formatter.formatCellValue(cell).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static CellType typeOf(Cell cell) {
        return cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
    }

    /** Values of one row. Each reader returns null and records an error when the value is invalid. */
    final class RowValues {

        private final Row row;
        private final List<ImportIssue> errors = new ArrayList<>();

        private RowValues(Row row) {
            this.row = row;
        }

        /** Row number as shown in Excel. */
        int excelRow() {
            return row.getRowNum() + 1;
        }

        List<ImportIssue> errors() {
            return errors;
        }

        void error(String field, String message) {
            errors.add(new ImportIssue(excelRow(), field == null ? null : mapping.column(field), message));
        }

        private Cell cell(String field) {
            Cell cell = row.getCell(columnIndex.get(field));
            if (cell == null || typeOf(cell) == CellType.BLANK
                    || (typeOf(cell) == CellType.STRING && cell.getStringCellValue().isBlank())) {
                error(field, "Valeur obligatoire manquante");
                return null;
            }
            return cell;
        }

        String text(String field) {
            Cell cell = cell(field);
            return cell == null ? null : formatter.formatCellValue(cell).trim();
        }

        LocalDate date(String field) {
            Cell cell = cell(field);
            if (cell == null) {
                return null;
            }
            if (typeOf(cell) == CellType.NUMERIC) {
                double value = cell.getNumericCellValue();
                if (DateUtil.isValidExcelDate(value)) {
                    return DateUtil.getLocalDateTime(value).toLocalDate();
                }
            } else if (typeOf(cell) == CellType.STRING) {
                String text = cell.getStringCellValue().trim();
                for (DateTimeFormatter format : DATE_FORMATS) {
                    try {
                        return LocalDate.parse(text, format);
                    } catch (DateTimeParseException ignored) {
                        // try the next format
                    }
                }
            }
            error(field, "Date invalide : « " + formatter.formatCellValue(cell) + " » (format attendu JJ/MM/AAAA)");
            return null;
        }

        /** A whole number between min and max (inclusive). */
        Integer integer(String field, int min, int max) {
            Cell cell = cell(field);
            if (cell == null) {
                return null;
            }
            Double value = null;
            if (typeOf(cell) == CellType.NUMERIC) {
                value = cell.getNumericCellValue();
            } else if (typeOf(cell) == CellType.STRING) {
                try {
                    value = Double.parseDouble(cell.getStringCellValue().replace(" ", "").replace(',', '.'));
                } catch (NumberFormatException ignored) {
                    // reported below
                }
            }
            if (value == null || value != Math.rint(value)) {
                error(field, "Nombre entier attendu : « " + formatter.formatCellValue(cell) + " »");
                return null;
            }
            if (value < min || value > max) {
                error(field, "Valeur hors limites : " + value.longValue()
                        + (max == Integer.MAX_VALUE ? " (minimum " + min + ")" : " (entre " + min + " et " + max + ")"));
                return null;
            }
            return value.intValue();
        }

        Shift shift(String field) {
            String text = text(field);
            if (text == null) {
                return null;
            }
            try {
                return Shift.fromLabel(text);
            } catch (IllegalArgumentException e) {
                error(field, "Équipe inconnue : « " + text + " » (valeurs possibles : Matin, Après-midi, Nuit)");
                return null;
            }
        }
    }
}
