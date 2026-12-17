package com.automation.reporting.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.generator.SampleExcelWriter;
import com.automation.reporting.generator.SyntheticDataFactory;
import com.automation.reporting.importer.ImportMappingProperties.FileMapping;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProductionFileParserTest {

    @TempDir
    static Path dir;

    private final ProductionFileParser parser = new ProductionFileParser(TestFiles.defaultMapping());

    @BeforeAll
    static void generateFiles() {
        TestFiles.generate(dir);
    }

    @Test
    void validFileGivesTheGeneratedRecords() {
        ParseResult<ProductionRecord> result = parser.parse(TestFiles.production(dir));

        assertThat(result.errors()).isEmpty();
        assertThat(result.records()).isEqualTo(
                new SyntheticDataFactory(42).generate(TestFiles.FROM, TestFiles.TO).production());
    }

    @Test
    void missingColumnIsReportedWithTheExpectedMessage() {
        ParseResult<ProductionRecord> result = parser.parse(TestFiles.invalid(dir, "01_colonne_manquante.xlsx"));

        assertThat(result.records()).isEmpty();
        assertThat(result.errors()).extracting(ImportIssue::message)
                .containsExactly("Le fichier est invalide : colonne Production_Date manquante.");
    }

    @Test
    void wrongValuesAreReportedWithRowAndColumn() {
        ParseResult<ProductionRecord> result = parser.parse(TestFiles.invalid(dir, "02_valeurs_incorrectes.xlsx"));

        // Data rows 2, 6, 10, 14 (0-based) are Excel rows 4, 8, 12, 16
        assertThat(result.errors()).extracting(ImportIssue::excelRow, ImportIssue::columnName)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(4, "Qty_Produced"),
                        org.assertj.core.groups.Tuple.tuple(8, "Qty_Target"),
                        org.assertj.core.groups.Tuple.tuple(12, "Shift"),
                        org.assertj.core.groups.Tuple.tuple(16, "Production_Date"));
        assertThat(result.errors().get(0).message()).contains("Nombre entier attendu").contains("N/A");
        assertThat(result.errors().get(1).message()).contains("hors limites");
        assertThat(result.errors().get(2).message()).contains("Équipe inconnue").contains("Soir");
        assertThat(result.errors().get(3).message()).contains("Date invalide").contains("32/13/2026");
        assertThat(result.isValid()).isFalse();
    }

    @Test
    void emptyRowsAreSkippedAndEmptyCellsReported() {
        ParseResult<ProductionRecord> result = parser.parse(TestFiles.invalid(dir, "03_lignes_vides.xlsx"));

        assertThat(result.emptyRows()).isEqualTo(2);
        assertThat(result.errors()).singleElement().satisfies(e -> {
            assertThat(e.columnName()).isEqualTo("Line");
            assertThat(e.message()).isEqualTo("Valeur obligatoire manquante");
        });
    }

    @Test
    void inconsistentDataIsReported() {
        ParseResult<ProductionRecord> result = parser.parse(TestFiles.invalid(dir, "04_incoherences.xlsx"));

        assertThat(result.errors()).extracting(ImportIssue::message).satisfiesExactly(
                m -> assertThat(m).contains("supérieur à la quantité produite"),
                m -> assertThat(m).contains("Ligne en double").contains("ligne 10"));
    }

    @Test
    void nonExcelFileIsRejected() {
        ParseResult<ProductionRecord> result = parser.parse(TestFiles.invalid(dir, "05_pas_un_excel.xlsx"));

        assertThat(result.errors()).extracting(ImportIssue::message)
                .containsExactly("Le fichier n'est pas un fichier Excel valide (.xlsx).");
    }

    @Test
    void columnNamesComeFromTheMapping() throws Exception {
        // A file whose date column is called "Date_Prod", in another order, with an extra column
        List<String> headers = new ArrayList<>(SampleExcelWriter.PRODUCTION_HEADERS);
        headers.set(0, "Date_Prod");
        headers.add("Commentaire");
        List<ProductionRecord> records = new SyntheticDataFactory(1).generate(TestFiles.FROM, TestFiles.FROM).production();
        List<List<Object>> rows = new ArrayList<>();
        for (ProductionRecord r : records) {
            List<Object> row = SampleExcelWriter.toRow(r);
            row.add("ok");
            rows.add(row);
        }
        Path file = dir.resolve("renamed.xlsx");
        new SampleExcelWriter().write(file, "Export", headers, rows);

        Map<String, String> columns = new HashMap<>(TestFiles.defaultMapping().production().columns());
        columns.put("date", "date_prod"); // header matching ignores case
        ImportMappingProperties mapping = new ImportMappingProperties(
                new FileMapping("Production", columns), TestFiles.defaultMapping().defects());

        ParseResult<ProductionRecord> result = new ProductionFileParser(mapping).parse(TestFiles.read(file));

        assertThat(result.errors()).isEmpty();
        assertThat(result.records()).isEqualTo(records);
    }
}
