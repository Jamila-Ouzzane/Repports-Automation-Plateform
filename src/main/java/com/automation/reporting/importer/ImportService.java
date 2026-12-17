package com.automation.reporting.importer;

import com.automation.reporting.data.DefectEntry;
import com.automation.reporting.data.DefectEntryRepository;
import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionEntry;
import com.automation.reporting.data.ProductionEntryRepository;
import com.automation.reporting.data.ProductionRecord;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Imports an Excel file: validates it, then saves its rows.
 *
 * <p>All or nothing: if any row has an error, nothing is saved and the batch
 * is rejected with the list of errors. A valid file replaces the data already
 * stored for the same days, so importing a file twice does not double the figures.
 */
@Service
public class ImportService {

    private final ProductionFileParser productionParser;
    private final DefectFileParser defectParser;
    private final ImportBatchRepository batches;
    private final ProductionEntryRepository productionEntries;
    private final DefectEntryRepository defectEntries;

    public ImportService(ProductionFileParser productionParser, DefectFileParser defectParser,
                         ImportBatchRepository batches, ProductionEntryRepository productionEntries,
                         DefectEntryRepository defectEntries) {
        this.productionParser = productionParser;
        this.defectParser = defectParser;
        this.batches = batches;
        this.productionEntries = productionEntries;
        this.defectEntries = defectEntries;
    }

    @Transactional
    public ImportBatch importFile(ImportFileType type, String originalFilename, byte[] content, String username) {
        String filename = cleanFilename(originalFilename);
        ImportBatch batch = batches.save(new ImportBatch(type, filename, username));

        if (!filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            batch.reject(List.of(ImportIssue.file("Format non supporté : seuls les fichiers Excel .xlsx sont acceptés.")), 0);
            return batch;
        }
        if (content.length == 0) {
            batch.reject(List.of(ImportIssue.file("Le fichier est vide.")), 0);
            return batch;
        }

        switch (type) {
            case PRODUCTION -> save(batch, productionParser.parse(content), ProductionRecord::date,
                    productionEntries::deleteByDates,
                    records -> productionEntries.saveAll(records.stream()
                            .map(r -> new ProductionEntry(batch.getId(), r)).toList()));
            case DEFAUTS -> save(batch, defectParser.parse(content), DefectRecord::date,
                    defectEntries::deleteByDates,
                    records -> defectEntries.saveAll(records.stream()
                            .map(r -> new DefectEntry(batch.getId(), r)).toList()));
        }
        return batch;
    }

    @Transactional(readOnly = true)
    public List<ImportBatch> recent() {
        return batches.findTop50ByOrderByUploadedAtDesc();
    }

    @Transactional(readOnly = true)
    public ImportBatch get(long id) {
        return batches.findWithIssues(id).orElseThrow(() -> new IllegalArgumentException("Import introuvable"));
    }

    private static <T> void save(ImportBatch batch, ParseResult<T> result, Function<T, LocalDate> dateOf,
                                 Function<Set<LocalDate>, Integer> deleteDays, Consumer<List<T>> saveAll) {
        if (!result.isValid()) {
            batch.reject(result.errors(), result.emptyRows());
            return;
        }
        TreeSet<LocalDate> days = new TreeSet<>();
        result.records().forEach(r -> days.add(dateOf.apply(r)));
        int replaced = deleteDays.apply(days);
        saveAll.accept(result.records());
        batch.accept(result.records().size(), result.emptyRows(), replaced, days.first(), days.last());
    }

    private static String cleanFilename(String name) {
        if (name == null || name.isBlank()) {
            return "fichier";
        }
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1).trim();
        return base.length() > 255 ? base.substring(base.length() - 255) : base;
    }
}
