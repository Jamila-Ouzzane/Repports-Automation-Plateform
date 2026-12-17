package com.automation.reporting.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.generator.SyntheticDataFactory;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DefectFileParserTest {

    @TempDir
    static Path dir;

    private final DefectFileParser parser = new DefectFileParser(TestFiles.defaultMapping());

    @BeforeAll
    static void generateFiles() {
        TestFiles.generate(dir);
    }

    @Test
    void validFileGivesTheGeneratedRecords() {
        ParseResult<DefectRecord> result = parser.parse(TestFiles.defects(dir));

        assertThat(result.errors()).isEmpty();
        assertThat(result.records()).isEqualTo(
                new SyntheticDataFactory(42).generate(TestFiles.FROM, TestFiles.TO).defects());
    }

    @Test
    void productionFileIsNotAcceptedAsDefectFile() {
        ParseResult<DefectRecord> result = parser.parse(TestFiles.production(dir));

        assertThat(result.isValid()).isFalse();
        assertThat(result.errors()).extracting(ImportIssue::message)
                .contains("Le fichier est invalide : colonne Inspection_Date manquante.");
    }
}
