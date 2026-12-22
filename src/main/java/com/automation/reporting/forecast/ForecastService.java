package com.automation.reporting.forecast;

import com.automation.reporting.anomaly.Metric.Family;
import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionDataSource;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.kpi.KpiThresholds;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Reads the last working days of each line from the active data source and forecasts their trend. */
@Service
public class ForecastService {

    private final ProductionDataSource dataSource;
    private final KpiThresholds thresholds;
    private final ForecastProperties settings;

    public ForecastService(ProductionDataSource dataSource, KpiThresholds thresholds, ForecastProperties settings) {
        this.dataSource = dataSource;
        this.thresholds = thresholds;
        this.settings = settings;
    }

    public int horizon() {
        return settings.horizon();
    }

    /** Forecasts from the most recent day with data, for one line or all lines ({@code line} null or blank). */
    public List<Trend> forecast(String line) {
        Optional<LocalDate> latest = dataSource.latestDate();
        if (!settings.enabled() || latest.isEmpty()) {
            return List.of();
        }
        LocalDate lastDay = latest.get();
        // Enough calendar days to cover the window, Sundays and holidays included
        LocalDate start = lastDay.minusDays(settings.window() * 2L);
        List<ProductionRecord> production = dataSource.fetchProduction(start, lastDay);
        List<DefectRecord> defects = dataSource.fetchDefects(start, lastDay);
        if (line != null && !line.isBlank()) {
            production = production.stream().filter(r -> r.line().equals(line)).toList();
            defects = defects.stream().filter(d -> d.line().equals(line)).toList();
        }
        return Forecaster.forecast(production, defects, lastDay, thresholds, settings);
    }

    /** Only the forecasts a user may see: production ones, quality ones, or both. */
    public static List<Trend> visible(List<Trend> trends, boolean production, boolean quality) {
        return trends.stream()
                .filter(t -> t.metric().family() == Family.PRODUCTION ? production : quality)
                .toList();
    }
}
