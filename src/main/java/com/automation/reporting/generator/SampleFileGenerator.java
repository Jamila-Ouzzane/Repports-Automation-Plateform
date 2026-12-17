package com.automation.reporting.generator;

import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.generator.SyntheticDataFactory.SimulatedData;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates a set of sample files: valid files to import, and deliberately
 * broken files to show the validation of phase 2.
 */
public class SampleFileGenerator {

    private final SyntheticDataFactory factory;
    private final SampleExcelWriter writer = new SampleExcelWriter();

    public SampleFileGenerator(long seed) {
        this.factory = new SyntheticDataFactory(seed);
    }

    /** Writes the files and returns their paths. */
    public List<Path> generate(LocalDate from, LocalDate to, Path outDir) throws IOException {
        SimulatedData data = factory.generate(from, to);
        String period = from + "_" + to;
        List<Path> written = new ArrayList<>();

        Path production = outDir.resolve("production_" + period + ".xlsx");
        writer.writeProduction(data.production(), production);
        written.add(production);

        Path defects = outDir.resolve("defauts_" + period + ".xlsx");
        writer.writeDefects(data.defects(), defects);
        written.add(defects);

        written.addAll(writeInvalidFiles(data.production(), outDir.resolve("invalid")));
        return written;
    }

    private List<Path> writeInvalidFiles(List<ProductionRecord> production, Path dir) throws IOException {
        List<ProductionRecord> sample = production.subList(0, Math.min(24, production.size()));
        List<String> headers = SampleExcelWriter.PRODUCTION_HEADERS;
        List<Path> written = new ArrayList<>();

        // 1. Required column missing: "colonne Production_Date manquante"
        List<List<Object>> rows = toRows(sample);
        rows.forEach(row -> row.remove(0));
        written.add(write(dir.resolve("01_colonne_manquante.xlsx"), headers.subList(1, headers.size()), rows));

        // 2. Wrong values: text in a number column, negative target, unknown shift, invalid date
        rows = toRows(sample);
        set(rows, 2, "Qty_Produced", "N/A");
        set(rows, 6, "Qty_Target", -50);
        set(rows, 10, "Shift", "Soir");
        set(rows, 14, "Production_Date", "32/13/2026");
        written.add(write(dir.resolve("02_valeurs_incorrectes.xlsx"), headers, rows));

        // 3. Empty rows in the middle, and a row with an empty required cell (Line)
        rows = toRows(sample);
        rows.add(5, null);
        rows.add(6, null);
        set(rows, 12, "Line", null);
        written.add(write(dir.resolve("03_lignes_vides.xlsx"), headers, rows));

        // 4. Inconsistent data: more defects than produced, and a duplicated row
        rows = toRows(sample);
        set(rows, 3, "Qty_Defects", 9999);
        rows.add(new ArrayList<>(rows.get(8)));
        written.add(write(dir.resolve("04_incoherences.xlsx"), headers, rows));

        // 5. Not an Excel file at all, but with an .xlsx extension
        Path notExcel = dir.resolve("05_pas_un_excel.xlsx");
        Files.createDirectories(dir);
        Files.writeString(notExcel, "Production_Date;Line;Qty_Produced\n2026-12-01;L01;450\n", StandardCharsets.UTF_8);
        written.add(notExcel);

        return written;
    }

    private static List<List<Object>> toRows(List<ProductionRecord> records) {
        List<List<Object>> rows = new ArrayList<>();
        records.forEach(r -> rows.add(SampleExcelWriter.toRow(r)));
        return rows;
    }

    private static void set(List<List<Object>> rows, int row, String column, Object value) {
        rows.get(row).set(SampleExcelWriter.PRODUCTION_HEADERS.indexOf(column), value);
    }

    private Path write(Path file, List<String> headers, List<List<Object>> rows) throws IOException {
        writer.write(file, SampleExcelWriter.PRODUCTION_SHEET, headers, rows);
        return file;
    }
}
