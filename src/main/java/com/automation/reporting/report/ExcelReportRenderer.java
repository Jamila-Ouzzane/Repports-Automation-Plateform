package com.automation.reporting.report;

import com.automation.reporting.report.ReportContent.CellKind;
import com.automation.reporting.report.ReportContent.Column;
import com.automation.reporting.report.ReportContent.Row;
import com.automation.reporting.report.ReportContent.Section;
import com.automation.reporting.report.ReportContent.Tile;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/**
 * Renders a report as an Excel workbook: a summary sheet with the indicators,
 * then one sheet per table. Cells hold real numbers (with number formats), so
 * the figures can be reused in Excel.
 */
@Component
public class ExcelReportRenderer {

    private static final short RED = IndexedColors.DARK_RED.getIndex();

    public byte[] render(ReportContent content) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(workbook);
            Set<String> sheetNames = new HashSet<>();
            writeSummary(workbook.createSheet(uniqueName("Synthèse", sheetNames)), content, styles);
            for (Section section : content.sections()) {
                writeSection(workbook.createSheet(uniqueName(section.title(), sheetNames)), content, section, styles);
            }
            workbook.getProperties().getCoreProperties().setTitle(content.title());
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void writeSummary(Sheet sheet, ReportContent content, Styles styles) {
        int r = writeHeading(sheet, content, content.title(), styles);
        org.apache.poi.ss.usermodel.Row header = sheet.createRow(r++);
        String[] headers = {"Indicateur", "Valeur", "Commentaire"};
        for (int c = 0; c < headers.length; c++) {
            text(header.createCell(c), headers[c], styles.header);
        }
        for (Tile tile : content.tiles()) {
            org.apache.poi.ss.usermodel.Row row = sheet.createRow(r++);
            text(row.createCell(0), tile.label(), styles.text);
            text(row.createCell(1), tile.value(), tile.alert() ? styles.alertText : styles.boldText);
            text(row.createCell(2), tile.note(), styles.text);
        }
        sheet.setColumnWidth(0, 28 * 256);
        sheet.setColumnWidth(1, 20 * 256);
        sheet.setColumnWidth(2, 40 * 256);
    }

    private void writeSection(Sheet sheet, ReportContent content, Section section, Styles styles) {
        int r = writeHeading(sheet, content, section.title(), styles);
        if (section.note() != null) {
            for (String line : section.note().split("\n")) {
                text(sheet.createRow(r++).createCell(0), line, styles.italic);
            }
            r++;
        }
        if (section.table() == null) {
            return;
        }
        var columns = section.table().columns();
        int headerRow = r;
        org.apache.poi.ss.usermodel.Row header = sheet.createRow(r++);
        for (int c = 0; c < columns.size(); c++) {
            text(header.createCell(c), columns.get(c).header(), styles.header);
            sheet.setColumnWidth(c, (c == 0 ? 26 : 16) * 256);
        }
        for (Row data : section.table().rows()) {
            org.apache.poi.ss.usermodel.Row row = sheet.createRow(r++);
            for (int c = 0; c < columns.size(); c++) {
                Column column = columns.get(c);
                Object value = data.values().get(c);
                Cell cell = row.createCell(c);
                CellStyle style = styles.forKind(column.kind(), data.alert());
                if (value instanceof Number number) {
                    cell.setCellValue(number.doubleValue());
                    cell.setCellStyle(style);
                } else {
                    text(cell, value == null ? "" : value.toString(), style);
                }
            }
        }
        sheet.createFreezePane(0, headerRow + 1);
        if (r > headerRow + 1) {
            sheet.setAutoFilter(new CellRangeAddress(headerRow, r - 1, 0, columns.size() - 1));
        }
    }

    /** Title, report name and period at the top of each sheet. Returns the next free row. */
    private int writeHeading(Sheet sheet, ReportContent content, String title, Styles styles) {
        text(sheet.createRow(0).createCell(0), title, styles.title);
        text(sheet.createRow(1).createCell(0), content.title() + " · " + content.periodLabel(), styles.text);
        text(sheet.createRow(2).createCell(0), content.generatedLabel(), styles.italic);
        return 4;
    }

    private static void text(Cell cell, String value, CellStyle style) {
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    /** Sheet names: 31 characters at most, no special characters, unique. */
    static String uniqueName(String wanted, Set<String> used) {
        String base = WorkbookUtil.createSafeSheetName(wanted);
        if (base.length() > 31) {
            base = base.substring(0, 31);
        }
        String name = base;
        for (int i = 2; used.contains(name.toLowerCase()); i++) {
            String suffix = " (" + i + ")";
            name = base.substring(0, Math.min(base.length(), 31 - suffix.length())) + suffix;
        }
        used.add(name.toLowerCase());
        return name;
    }

    private static final class Styles {
        final CellStyle title;
        final CellStyle header;
        final CellStyle text;
        final CellStyle boldText;
        final CellStyle alertText;
        final CellStyle italic;
        private final Map<CellKind, CellStyle> normal = new EnumMap<>(CellKind.class);
        private final Map<CellKind, CellStyle> alert = new EnumMap<>(CellKind.class);

        Styles(Workbook wb) {
            title = style(wb, font(wb, 14, true, false, null));
            header = style(wb, font(wb, 10, true, false, IndexedColors.WHITE.getIndex()));
            header.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            text = style(wb, font(wb, 10, false, false, null));
            boldText = style(wb, font(wb, 10, true, false, null));
            alertText = style(wb, font(wb, 10, true, false, RED));
            italic = style(wb, font(wb, 10, false, true, null));

            Font plain = font(wb, 10, false, false, null);
            Font red = font(wb, 10, true, false, RED);
            for (CellKind kind : CellKind.values()) {
                normal.put(kind, numberStyle(wb, plain, kind));
                alert.put(kind, numberStyle(wb, red, kind));
            }
        }

        CellStyle forKind(CellKind kind, boolean isAlert) {
            return (isAlert ? alert : normal).get(kind);
        }

        private static CellStyle numberStyle(Workbook wb, Font font, CellKind kind) {
            CellStyle style = style(wb, font);
            String format = switch (kind) {
                case TEXT -> null;
                case INTEGER -> "#,##0";
                case SIGNED -> "+#,##0;-#,##0;0";
                case PERCENT_1 -> "0.0%";
                case PERCENT_2 -> "0.00%";
            };
            if (format != null) {
                style.setDataFormat(wb.createDataFormat().getFormat(format));
                style.setAlignment(HorizontalAlignment.RIGHT);
            }
            return style;
        }

        private static CellStyle style(Workbook wb, Font font) {
            CellStyle style = wb.createCellStyle();
            style.setFont(font);
            return style;
        }

        private static Font font(Workbook wb, int size, boolean bold, boolean italic, Short color) {
            Font font = wb.createFont();
            font.setFontHeightInPoints((short) size);
            font.setBold(bold);
            font.setItalic(italic);
            if (color != null) {
                font.setColor(color);
            }
            return font;
        }
    }
}
