package com.automation.reporting.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.automation.reporting.data.DefectEntryRepository;
import com.automation.reporting.data.ProductionDataSource;
import com.automation.reporting.data.ProductionEntryRepository;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ImportServiceTest {

    @TempDir
    static Path dir;

    @Autowired
    ImportService service;

    @Autowired
    ProductionEntryRepository productionEntries;

    @Autowired
    DefectEntryRepository defectEntries;

    @Autowired
    ProductionDataSource dataSource;

    @BeforeAll
    static void generateFiles() {
        TestFiles.generate(dir);
    }

    @Test
    void validProductionFileIsSaved() {
        ImportBatch batch = service.importFile(ImportFileType.PRODUCTION, "C:\\exports\\production.xlsx",
                TestFiles.production(dir), "manager");

        assertThat(batch.getStatus()).isEqualTo(ImportStatus.VALIDE);
        assertThat(batch.getFilename()).isEqualTo("production.xlsx");
        // 1–5 December 2026: 5 working days (no Sunday) x 3 shifts x 8 lines
        assertThat(batch.getRowCount()).isEqualTo(5 * 24);
        assertThat(batch.getPeriodFrom()).isEqualTo(TestFiles.FROM);
        assertThat(batch.getPeriodTo()).isEqualTo(TestFiles.TO);
        assertThat(productionEntries.count()).isEqualTo(5 * 24);
        assertThat(dataSource.fetchProduction(TestFiles.FROM, TestFiles.TO)).hasSize(5 * 24);
        assertThat(dataSource.latestDate()).contains(TestFiles.TO);
    }

    @Test
    void reimportingTheSameFileReplacesInsteadOfDoubling() {
        service.importFile(ImportFileType.PRODUCTION, "production.xlsx", TestFiles.production(dir), "manager");
        ImportBatch second = service.importFile(ImportFileType.PRODUCTION, "production.xlsx",
                TestFiles.production(dir), "manager");

        assertThat(second.getReplacedRows()).isEqualTo(5 * 24);
        assertThat(productionEntries.count()).isEqualTo(5 * 24);
    }

    @Test
    void invalidFileIsRejectedAndNothingIsSaved() {
        ImportBatch batch = service.importFile(ImportFileType.PRODUCTION, "valeurs.xlsx",
                TestFiles.invalid(dir, "02_valeurs_incorrectes.xlsx"), "manager");

        assertThat(batch.getStatus()).isEqualTo(ImportStatus.REJETE);
        assertThat(batch.getErrorCount()).isEqualTo(4);
        assertThat(service.get(batch.getId()).getIssues()).hasSize(4);
        assertThat(productionEntries.count()).isZero();
    }

    @Test
    void wrongExtensionIsRejected() {
        ImportBatch batch = service.importFile(ImportFileType.PRODUCTION, "export.csv",
                TestFiles.production(dir), "manager");

        assertThat(batch.getStatus()).isEqualTo(ImportStatus.REJETE);
        assertThat(batch.getIssues()).extracting(ImportIssue::message).singleElement().asString().contains(".xlsx");
    }

    @Test
    void defectFileIsSaved() {
        ImportBatch batch = service.importFile(ImportFileType.DEFAUTS, "defauts.xlsx",
                TestFiles.defects(dir), "manager");

        assertThat(batch.getStatus()).isEqualTo(ImportStatus.VALIDE);
        assertThat(defectEntries.count()).isEqualTo(batch.getRowCount()).isPositive();
        assertThat(dataSource.fetchDefects(TestFiles.FROM, TestFiles.TO)).hasSize(batch.getRowCount());
    }
}
