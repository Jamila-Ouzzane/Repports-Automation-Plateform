package com.automation.reporting.importer;

import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Maps the application's fields to the column names of the Excel files
 * ({@code app.import} in application.yml).
 *
 * <p>When the real export format is known, only application.yml changes:
 * e.g. {@code date: Date_Prod} instead of {@code date: Production_Date}.
 */
@ConfigurationProperties(prefix = "app.import")
public record ImportMappingProperties(FileMapping production, FileMapping defects) {

    /** Field keys of the production file. */
    public static final List<String> PRODUCTION_FIELDS = List.of(
            "date", "shift", "line", "project", "reference",
            "qty-target", "qty-produced", "qty-defects", "downtime-min");

    /** Field keys of the defects file. */
    public static final List<String> DEFECT_FIELDS = List.of(
            "date", "shift", "line", "reference", "defect-type", "station", "count");

    public ImportMappingProperties {
        requireComplete("production", production, PRODUCTION_FIELDS);
        requireComplete("defects", defects, DEFECT_FIELDS);
    }

    public record FileMapping(String sheet, Map<String, String> columns) {

        /** The Excel column name for a field, e.g. {@code column("date")} gives "Production_Date". */
        public String column(String field) {
            String name = columns.get(field);
            if (name == null) {
                throw new IllegalArgumentException("Aucune colonne configurée pour le champ '" + field + "'");
            }
            return name;
        }
    }

    private static void requireComplete(String file, FileMapping mapping, List<String> fields) {
        if (mapping == null || mapping.columns() == null) {
            throw new IllegalStateException("app.import." + file + ".columns n'est pas configuré");
        }
        List<String> missing = fields.stream().filter(f -> !mapping.columns().containsKey(f)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("app.import." + file + ".columns : champs manquants " + missing);
        }
    }
}
