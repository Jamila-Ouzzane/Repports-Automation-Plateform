package com.automation.reporting.erp;

import com.automation.reporting.data.DefectEntry;
import com.automation.reporting.data.DefectEntryRepository;
import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionDataSource;
import com.automation.reporting.data.ProductionRecord;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Production data read from the company ERP (read-only). Defect details come from the ERP when
 * {@code app.erp.queries.defects} is set, otherwise from the imported Excel defect files.
 */
@Component
@ConditionalOnProperty(name = "app.datasource.mode", havingValue = "erp")
public class ErpDataSource implements ProductionDataSource {

    private final ErpGateway erp;
    private final DefectEntryRepository importedDefects;

    public ErpDataSource(ErpGateway erp, DefectEntryRepository importedDefects) {
        if (!erp.isConfigured()) {
            throw new IllegalStateException(
                    "app.datasource.mode=erp mais la connexion ERP n'est pas configurée (app.erp.url / ERP_URL)");
        }
        this.erp = erp;
        this.importedDefects = importedDefects;
    }

    @Override
    public List<ProductionRecord> fetchProduction(LocalDate from, LocalDate to) {
        return erp.fetchProduction(from, to);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DefectRecord> fetchDefects(LocalDate from, LocalDate to) {
        if (erp.hasDefectQuery()) {
            return erp.fetchDefects(from, to);
        }
        return importedDefects.findBetween(from, to).stream().map(DefectEntry::toRecord).toList();
    }

    @Override
    public Optional<LocalDate> latestDate() {
        return erp.latestDate();
    }
}
