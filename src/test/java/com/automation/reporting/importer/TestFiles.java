package com.automation.reporting.importer;

import com.automation.reporting.generator.SampleExcelWriter;
import com.automation.reporting.generator.SampleFileGenerator;
import com.automation.reporting.importer.ImportMappingProperties.FileMapping;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Sample files and the default column mapping, for tests. */
final class TestFiles {

    static final LocalDate FROM = LocalDate.of(2026, 12, 1);
    static final LocalDate TO = LocalDate.of(2026, 12, 5);

    private TestFiles() {
    }

    /** Same mapping as application.yml: field i -> header i. */
    static ImportMappingProperties defaultMapping() {
        return new ImportMappingProperties(
                new FileMapping(SampleExcelWriter.PRODUCTION_SHEET,
                        zip(ImportMappingProperties.PRODUCTION_FIELDS, SampleExcelWriter.PRODUCTION_HEADERS)),
                new FileMapping(SampleExcelWriter.DEFECTS_SHEET,
                        zip(ImportMappingProperties.DEFECT_FIELDS, SampleExcelWriter.DEFECT_HEADERS)));
    }

    /** Generates the sample files (1–5 December 2026, seed 42) into {@code dir}. */
    static void generate(Path dir) {
        try {
            new SampleFileGenerator(42).generate(FROM, TO, dir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static byte[] production(Path dir) {
        return read(dir.resolve("production_" + FROM + "_" + TO + ".xlsx"));
    }

    static byte[] defects(Path dir) {
        return read(dir.resolve("defauts_" + FROM + "_" + TO + ".xlsx"));
    }

    static byte[] invalid(Path dir, String name) {
        return read(dir.resolve("invalid").resolve(name));
    }

    static byte[] read(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<String, String> zip(List<String> keys, List<String> values) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < keys.size(); i++) {
            map.put(keys.get(i), values.get(i));
        }
        return map;
    }
}
