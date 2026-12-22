package com.automation.reporting.anomaly;

import com.automation.reporting.anomaly.Metric.Family;
import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionDataSource;
import com.automation.reporting.data.ProductionRecord;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

/** Reads the period and its history from the active data source and finds the unusual days. */
@Service
public class AnomalyService {

    private final ProductionDataSource dataSource;
    private final AnomalyProperties settings;

    public AnomalyService(ProductionDataSource dataSource, AnomalyProperties settings) {
        this.dataSource = dataSource;
        this.settings = settings;
    }

    /** Anomalies of the period, for one line or all lines ({@code line} null or blank). */
    public List<Anomaly> detect(LocalDate from, LocalDate to, String line) {
        if (!settings.enabled()) {
            return List.of();
        }
        // Enough calendar days to cover the history window, Sundays and holidays included
        LocalDate historyStart = from.minusDays(settings.window() * 2L);
        List<ProductionRecord> production = dataSource.fetchProduction(historyStart, to);
        List<DefectRecord> defects = dataSource.fetchDefects(historyStart, to);
        if (line != null && !line.isBlank()) {
            production = production.stream().filter(r -> r.line().equals(line)).toList();
            defects = defects.stream().filter(d -> d.line().equals(line)).toList();
        }
        return AnomalyDetector.detect(production, defects, from, to, settings);
    }

    /** Only the anomalies a user may see: production ones, quality ones, or both. */
    public static List<Anomaly> visible(List<Anomaly> anomalies, boolean production, boolean quality) {
        return anomalies.stream()
                .filter(a -> a.metric().family() == Family.PRODUCTION ? production : quality)
                .toList();
    }
}
