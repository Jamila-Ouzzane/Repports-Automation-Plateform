package com.automation.reporting.data;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Data from the Excel files imported in the application. */
@Component
@ConditionalOnProperty(name = "app.datasource.mode", havingValue = "excel")
@Transactional(readOnly = true)
public class ExcelDataSource implements ProductionDataSource {

    private final ProductionEntryRepository production;
    private final DefectEntryRepository defects;

    public ExcelDataSource(ProductionEntryRepository production, DefectEntryRepository defects) {
        this.production = production;
        this.defects = defects;
    }

    @Override
    public List<ProductionRecord> fetchProduction(LocalDate from, LocalDate to) {
        return production.findBetween(from, to).stream().map(ProductionEntry::toRecord).toList();
    }

    @Override
    public List<DefectRecord> fetchDefects(LocalDate from, LocalDate to) {
        return defects.findBetween(from, to).stream().map(DefectEntry::toRecord).toList();
    }

    @Override
    public Optional<LocalDate> latestDate() {
        return production.findLatestDate();
    }
}
