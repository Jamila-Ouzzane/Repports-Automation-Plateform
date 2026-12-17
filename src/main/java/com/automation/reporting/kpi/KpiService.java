package com.automation.reporting.kpi;

import com.automation.reporting.data.ProductionDataSource;
import java.time.LocalDate;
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
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("La date de fin est avant la date de début");
        }
        return KpiCalculator.calculate(dataSource.fetchProduction(from, to), dataSource.fetchDefects(from, to),
                from, to, granularity, thresholds);
    }

    /** The last {@code days} days up to the most recent day with data, or empty if there is no data. */
    public Optional<KpiReport> latestDays(int days) {
        return dataSource.latestDate().map(to -> compute(to.minusDays(days - 1L), to));
    }
}
