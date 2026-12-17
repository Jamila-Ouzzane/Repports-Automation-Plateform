package com.automation.reporting.importer;

import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.data.Shift;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Reads and validates a production file.
 *
 * <p>Rules: every column is required; quantities are whole numbers ≥ 0;
 * defects cannot exceed the quantity produced; downtime is between 0 and the
 * length of a shift; only one row per date, shift and line.
 */
@Component
public class ProductionFileParser {

    /** Length of a shift in minutes: maximum downtime. */
    static final int SHIFT_MINUTES = 480;

    private final ImportMappingProperties mapping;

    public ProductionFileParser(ImportMappingProperties mapping) {
        this.mapping = mapping;
    }

    public ParseResult<ProductionRecord> parse(byte[] content) {
        List<ProductionRecord> records = new ArrayList<>();
        List<ImportIssue> errors = new ArrayList<>();
        Map<String, Integer> firstRowByKey = new HashMap<>();

        ExcelTable.Outcome outcome = ExcelTable.read(content, mapping.production(),
                ImportMappingProperties.PRODUCTION_FIELDS, row -> {
                    LocalDate date = row.date("date");
                    Shift shift = row.shift("shift");
                    String line = row.text("line");
                    String project = row.text("project");
                    String reference = row.text("reference");
                    Integer target = row.integer("qty-target", 0, Integer.MAX_VALUE);
                    Integer produced = row.integer("qty-produced", 0, Integer.MAX_VALUE);
                    Integer defects = row.integer("qty-defects", 0, Integer.MAX_VALUE);
                    Integer downtime = row.integer("downtime-min", 0, SHIFT_MINUTES);

                    if (produced != null && defects != null && defects > produced) {
                        row.error("qty-defects", "Nombre de défauts (" + defects
                                + ") supérieur à la quantité produite (" + produced + ")");
                    }
                    if (date != null && shift != null && line != null) {
                        String key = date + "|" + shift + "|" + line;
                        Integer previous = firstRowByKey.putIfAbsent(key, row.excelRow());
                        if (previous != null) {
                            row.error(null, "Ligne en double : même date, équipe et ligne que la ligne " + previous);
                        }
                    }

                    if (row.errors().isEmpty()) {
                        records.add(new ProductionRecord(date, shift, line, project, reference,
                                target, produced, defects, downtime));
                    } else {
                        errors.addAll(row.errors());
                    }
                });

        if (!outcome.fileErrors().isEmpty()) {
            return ParseResult.rejected(outcome.fileErrors());
        }
        if (records.isEmpty() && errors.isEmpty()) {
            errors.add(ImportIssue.file("Le fichier ne contient aucune donnée."));
        }
        return new ParseResult<>(records, errors, outcome.emptyRows());
    }
}
