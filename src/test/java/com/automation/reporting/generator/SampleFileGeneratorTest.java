package com.automation.reporting.generator;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SampleFileGeneratorTest {

    @TempDir
    Path dir;

    @Test
    void writesValidAndInvalidFiles() throws Exception {
        List<Path> files = new SampleFileGenerator(42)
                .generate(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5), dir);

        assertThat(files).extracting(p -> p.getFileName().toString()).containsExactly(
                "production_2026-12-01_2026-12-05.xlsx",
                "defauts_2026-12-01_2026-12-05.xlsx",
                "01_colonne_manquante.xlsx",
                "02_valeurs_incorrectes.xlsx",
                "03_lignes_vides.xlsx",
                "04_incoherences.xlsx",
                "05_pas_un_excel.xlsx");
    }

    @Test
    void productionFileHasExpectedHeadersAndRows() throws Exception {
        Path file = new SampleFileGenerator(42)
                .generate(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), dir).getFirst();

        try (Workbook workbook = WorkbookFactory.create(file.toFile())) {
            Sheet sheet = workbook.getSheet(SampleExcelWriter.PRODUCTION_SHEET);
            assertThat(headers(sheet.getRow(0))).isEqualTo(SampleExcelWriter.PRODUCTION_HEADERS);
            assertThat(sheet.getLastRowNum()).isEqualTo(3 * 8); // 1 day x 3 shifts x 8 lines
            assertThat(sheet.getRow(1).getCell(0).getLocalDateTimeCellValue().toLocalDate())
                    .isEqualTo(LocalDate.of(2026, 12, 1));
        }
    }

    @Test
    void missingColumnFileHasNoDateColumn() throws Exception {
        new SampleFileGenerator(42).generate(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), dir);

        try (Workbook workbook = WorkbookFactory.create(dir.resolve("invalid/01_colonne_manquante.xlsx").toFile())) {
            assertThat(headers(workbook.getSheetAt(0).getRow(0))).doesNotContain("Production_Date");
        }
    }

    private static List<String> headers(Row row) {
        List<String> names = new ArrayList<>();
        row.forEach(cell -> names.add(cell.getStringCellValue()));
        return names;
    }
}
