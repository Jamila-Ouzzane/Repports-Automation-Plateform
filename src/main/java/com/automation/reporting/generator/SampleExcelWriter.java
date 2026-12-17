package com.automation.reporting.generator;

import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Writes simulated data to .xlsx files in the simulated export format.
 * The header names must match the defaults of {@code app.import} in application.yml.
 */
public class SampleExcelWriter {

    public static final String PRODUCTION_SHEET = "Production";
    public static final String DEFECTS_SHEET = "Defauts";

    public static final List<String> PRODUCTION_HEADERS = List.of(
            "Production_Date", "Shift", "Line", "Project", "Reference",
            "Qty_Target", "Qty_Produced", "Qty_Defects", "Downtime_Min");

    public static final List<String> DEFECT_HEADERS = List.of(
            "Inspection_Date", "Shift", "Line", "Reference",
            "Defect_Type", "Station", "Defect_Count");

    public static List<Object> toRow(ProductionRecord r) {
        return new ArrayList<>(Arrays.asList(r.date(), r.shift().label(), r.line(), r.project(),
                r.reference(), r.qtyTarget(), r.qtyProduced(), r.qtyDefects(), r.downtimeMin()));
    }

    public static List<Object> toRow(DefectRecord r) {
        return new ArrayList<>(Arrays.asList(r.date(), r.shift().label(), r.line(), r.reference(),
                r.defectType(), r.station(), r.count()));
    }

    public void writeProduction(List<ProductionRecord> records, Path file) throws IOException {
        write(file, PRODUCTION_SHEET, PRODUCTION_HEADERS, records.stream().map(SampleExcelWriter::toRow).toList());
    }

    public void writeDefects(List<DefectRecord> records, Path file) throws IOException {
        write(file, DEFECTS_SHEET, DEFECT_HEADERS, records.stream().map(SampleExcelWriter::toRow).toList());
    }

    /**
     * Writes one sheet. A {@code null} row leaves an empty row; a {@code null}
     * value leaves an empty cell. Values can be LocalDate, Number or String.
     */
    public void write(Path file, String sheetName, List<String> headers, List<List<Object>> rows) throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(sheetName);

            CellStyle headerStyle = workbook.createCellStyle();
            Font bold = workbook.createFont();
            bold.setBold(true);
            headerStyle.setFont(bold);

            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));

            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < headers.size(); c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(headers.get(c));
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(c, Math.max(12, headers.get(c).length() + 4) * 256);
            }

            for (int r = 0; r < rows.size(); r++) {
                List<Object> values = rows.get(r);
                if (values == null) {
                    continue;
                }
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < values.size(); c++) {
                    Object value = values.get(c);
                    if (value == null) {
                        continue;
                    }
                    Cell cell = row.createCell(c);
                    switch (value) {
                        case LocalDate date -> {
                            cell.setCellValue(date);
                            cell.setCellStyle(dateStyle);
                        }
                        case Number number -> cell.setCellValue(number.doubleValue());
                        default -> cell.setCellValue(value.toString());
                    }
                }
            }
            sheet.createFreezePane(0, 1);

            Files.createDirectories(file.toAbsolutePath().getParent());
            try (OutputStream out = Files.newOutputStream(file)) {
                workbook.write(out);
            }
        }
    }
}
