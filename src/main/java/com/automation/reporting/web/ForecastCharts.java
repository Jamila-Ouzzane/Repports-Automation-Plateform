package com.automation.reporting.web;

import com.automation.reporting.forecast.Trend;
import com.automation.reporting.forecast.Trend.Point;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Data of the small trend charts of the forecasts (drawn by dashboard.js), in percent.
 * Index i draws in the canvas {@code forecast-i}.
 */
public final class ForecastCharts {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");

    private ForecastCharts() {
    }

    public static List<Map<String, Object>> of(List<Trend> trends, int limit) {
        List<Map<String, Object>> charts = new ArrayList<>();
        for (Trend t : trends.stream().limit(limit).toList()) {
            List<String> labels = new ArrayList<>();
            List<Double> history = new ArrayList<>();
            List<Double> projection = new ArrayList<>();
            for (Point p : t.history()) {
                labels.add(p.date().format(DAY));
                history.add(percent(p.value()));
                projection.add(null);
            }
            // The forecast starts from the trend's current level, at the last known day
            projection.set(projection.size() - 1, percent(t.current()));
            for (Point p : t.projection()) {
                labels.add(p.date().format(DAY));
                history.add(null);
                projection.add(percent(p.value()));
            }
            Map<String, Object> chart = new LinkedHashMap<>();
            chart.put("label", t.metric().label());
            chart.put("labels", labels);
            chart.put("history", history);
            chart.put("projection", projection);
            chart.put("limit", percent(t.limit()));
            chart.put("higherIsWorse", t.metric().higherIsWorse());
            charts.add(chart);
        }
        return charts;
    }

    private static Double percent(double fraction) {
        return Math.round(fraction * 10000) / 100.0;
    }
}
