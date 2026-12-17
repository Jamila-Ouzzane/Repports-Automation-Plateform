package com.automation.reporting.web;

import com.automation.reporting.kpi.Figures;
import com.automation.reporting.kpi.KpiReport;
import com.automation.reporting.kpi.KpiReport.DefectShare;
import com.automation.reporting.kpi.KpiReport.Group;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Data for the dashboard charts, as plain lists and numbers so it can be written
 * into the page as JavaScript. Rates are in percent (98.63), rounded to 2 decimals;
 * a rate that cannot be computed is null (a gap in the chart).
 */
final class DashboardCharts {

    private DashboardCharts() {
    }

    static Map<String, Object> of(KpiReport kpi) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("achievementTarget", percent(kpi.thresholds().achievementTarget()));
        data.put("qualityTarget", percent(kpi.thresholds().qualityTarget()));

        List<Figures> periods = kpi.trend().stream().map(KpiReport.Period::figures).toList();
        data.put("periods", Map.of(
                "labels", kpi.trend().stream().map(p -> kpi.granularity().shortLabel(p.start())).toList(),
                "produced", map(periods, Figures::produced),
                "target", map(periods, Figures::target),
                "defectRate", map(periods, f -> percent(f.defectRate())),
                "quality", map(periods, f -> percent(f.qualityRate()))));

        data.put("lines", groups(kpi.byLine()));
        data.put("shifts", groups(kpi.byShift()));

        List<DefectShare> pareto = kpi.defectPareto();
        data.put("pareto", Map.of(
                "labels", pareto.stream().map(DefectShare::defectType).toList(),
                "counts", pareto.stream().map(DefectShare::count).toList(),
                "cumulative", pareto.stream().map(d -> percent(d.cumulativeShare())).toList()));
        return data;
    }

    private static Map<String, Object> groups(List<Group> groups) {
        List<Figures> figures = groups.stream().map(Group::figures).toList();
        return Map.of(
                "labels", groups.stream().map(Group::label).toList(),
                "produced", map(figures, Figures::produced),
                "target", map(figures, Figures::target),
                "achievement", map(figures, f -> percent(f.achievementRate())),
                "quality", map(figures, f -> percent(f.qualityRate())));
    }

    private static <T> List<T> map(List<Figures> figures, Function<Figures, T> value) {
        return figures.stream().map(value).toList();
    }

    static Double percent(Double fraction) {
        return fraction == null ? null : Math.round(fraction * 10_000) / 100.0;
    }
}
