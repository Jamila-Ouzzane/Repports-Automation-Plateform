package com.automation.reporting.kpi;

import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.data.Shift;
import com.automation.reporting.kpi.KpiReport.DefectShare;
import com.automation.reporting.kpi.KpiReport.Group;
import com.automation.reporting.kpi.KpiReport.Period;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Computes the indicators. Pure calculation, no database: easy to test. */
public final class KpiCalculator {

    private KpiCalculator() {
    }

    /** Only the records between {@code from} and {@code to} (inclusive) are used. */
    public static KpiReport calculate(List<ProductionRecord> production, List<DefectRecord> defects,
                                      LocalDate from, LocalDate to, Granularity granularity,
                                      KpiThresholds thresholds) {
        List<ProductionRecord> rows = production.stream()
                .filter(r -> !r.date().isBefore(from) && !r.date().isAfter(to)).toList();
        List<DefectRecord> defectRows = defects.stream()
                .filter(d -> !d.date().isBefore(from) && !d.date().isAfter(to)).toList();

        return new KpiReport(from, to, granularity, thresholds,
                Figures.of(rows),
                groups(rows, ProductionRecord::line),
                shiftGroups(rows),
                groups(rows, ProductionRecord::project),
                trend(rows, granularity),
                pareto(defectRows),
                defectRows.stream().mapToLong(DefectRecord::count).sum());
    }

    /** Groups sorted by key (L01, L02…). */
    private static List<Group> groups(List<ProductionRecord> rows, Function<ProductionRecord, String> key) {
        Map<String, List<ProductionRecord>> byKey = rows.stream()
                .collect(Collectors.groupingBy(key, TreeMap::new, Collectors.toList()));
        List<Group> result = new ArrayList<>();
        byKey.forEach((k, list) -> result.add(new Group(k, k, Figures.of(list))));
        return result;
    }

    /** Shifts in the order of the day: Matin, Après-midi, Nuit. */
    private static List<Group> shiftGroups(List<ProductionRecord> rows) {
        Map<Shift, List<ProductionRecord>> byShift = rows.stream()
                .collect(Collectors.groupingBy(ProductionRecord::shift, TreeMap::new, Collectors.toList()));
        List<Group> result = new ArrayList<>();
        byShift.forEach((shift, list) -> result.add(new Group(shift.name(), shift.label(), Figures.of(list))));
        return result;
    }

    /** One entry per period that has data, in date order. */
    private static List<Period> trend(List<ProductionRecord> rows, Granularity granularity) {
        Map<LocalDate, List<ProductionRecord>> byPeriod = rows.stream()
                .collect(Collectors.groupingBy(r -> granularity.periodStart(r.date()), TreeMap::new, Collectors.toList()));
        List<Period> result = new ArrayList<>();
        byPeriod.forEach((start, list) ->
                result.add(new Period(start, granularity.periodLabel(start), Figures.of(list))));
        return result;
    }

    /** Defect types from most to least frequent, with their share and cumulative share. */
    private static List<DefectShare> pareto(List<DefectRecord> defects) {
        Map<String, long[]> counts = new LinkedHashMap<>();
        Map<String, String> stations = new LinkedHashMap<>();
        for (DefectRecord d : defects) {
            counts.computeIfAbsent(d.defectType(), k -> new long[1])[0] += d.count();
            stations.putIfAbsent(d.defectType(), d.station());
        }
        long total = counts.values().stream().mapToLong(c -> c[0]).sum();
        if (total == 0) {
            return List.of();
        }

        List<Map.Entry<String, long[]>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort(Comparator.comparingLong((Map.Entry<String, long[]> e) -> e.getValue()[0]).reversed()
                .thenComparing(Map.Entry::getKey));

        List<DefectShare> result = new ArrayList<>();
        long running = 0;
        for (Map.Entry<String, long[]> e : sorted) {
            long count = e.getValue()[0];
            running += count;
            result.add(new DefectShare(e.getKey(), stations.get(e.getKey()), count,
                    (double) count / total, (double) running / total));
        }
        return result;
    }
}
