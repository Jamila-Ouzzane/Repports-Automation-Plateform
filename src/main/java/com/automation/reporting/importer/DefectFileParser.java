package com.automation.reporting.importer;

import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.Shift;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Reads and validates a defects file.
 *
 * <p>Rules: every column is required; the count is a whole number ≥ 1;
 * only one row per date, shift, line, reference and defect type.
 */
@Component
public class DefectFileParser {

    private final ImportMappingProperties mapping;

    public DefectFileParser(ImportMappingProperties mapping) {
        this.mapping = mapping;
    }

    public ParseResult<DefectRecord> parse(byte[] content) {
        List<DefectRecord> records = new ArrayList<>();
        List<ImportIssue> errors = new ArrayList<>();
        Map<String, Integer> firstRowByKey = new HashMap<>();

        ExcelTable.Outcome outcome = ExcelTable.read(content, mapping.defects(),
                ImportMappingProperties.DEFECT_FIELDS, row -> {
                    LocalDate date = row.date("date");
                    Shift shift = row.shift("shift");
                    String line = row.text("line");
                    String reference = row.text("reference");
                    String defectType = row.text("defect-type");
                    String station = row.text("station");
                    Integer count = row.integer("count", 1, Integer.MAX_VALUE);

                    if (date != null && shift != null && line != null && reference != null && defectType != null) {
                        String key = date + "|" + shift + "|" + line + "|" + reference + "|" + defectType;
                        Integer previous = firstRowByKey.putIfAbsent(key, row.excelRow());
                        if (previous != null) {
                            row.error(null, "Ligne en double : même date, équipe, ligne, référence et défaut que la ligne "
                                    + previous);
                        }
                    }

                    if (row.errors().isEmpty()) {
                        records.add(new DefectRecord(date, shift, line, reference, defectType, station, count));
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
