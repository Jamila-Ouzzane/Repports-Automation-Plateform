package com.automation.reporting.kpi;

import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionDataSource;
import com.automation.reporting.data.ProductionRecord;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Fetches the data of a period from the active data source and computes its indicators. */
@Service
public class KpiService {

    private final ProductionDataSource dataSource;
    private final KpiThresholds thresholds;

    public KpiService(ProductionDataSource dataSource, KpiThresholds thresholds) {
        this.dataSource = dataSource;
        this.thresholds = thresholds;
    }

    /** Trend granularity chosen from the length of the period. */
    public KpiReport compute(LocalDate from, LocalDate to) {
        return compute(from, to, Granularity.forRange(from, to));
    }

    public KpiReport compute(LocalDate from, LocalDate to, Granularity granularity) {
        return compute(from, to, granularity, null);
    }

    /**
     * Indicators of one production line only, or of all lines when {@code line} is null or blank.
     */
    public KpiReport compute(LocalDate from, LocalDate to, Granularity granularity, String line) {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("La date de fin est avant la date de début");
        }
        List<ProductionRecord> production = dataSource.fetchProduction(from, to);
        List<DefectRecord> defects = dataSource.fetchDefects(from, to);
        if (line != null && !line.isBlank()) {
            production = production.stream().filter(r -> r.line().equals(line)).toList();
            defects = defects.stream().filter(d -> d.line().equals(line)).toList();
        }
        return KpiCalculator.calculate(production, defects, from, to, granularity, thresholds);
    }

    /** Production lines that have data in the period, sorted. */
    public List<String> lines(LocalDate from, LocalDate to) {
        return dataSource.fetchProduction(from, to).stream().map(ProductionRecord::line).distinct().sorted().toList();
    }

    public Optional<LocalDate> latestDate() {
        return dataSource.latestDate();
    }

    /** The last {@code days} days up to the most recent day with data, or empty if there is no data. */
    public Optional<KpiReport> latestDays(int days) {
        return dataSource.latestDate().map(to -> compute(to.minusDays(days - 1L), to));
    }
}
