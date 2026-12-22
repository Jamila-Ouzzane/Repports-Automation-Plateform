package com.automation.reporting.anomaly;

import com.automation.reporting.anomaly.Anomaly.Severity;
import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.data.Shift;
import com.automation.reporting.kpi.Figures;
import com.automation.reporting.web.Formats;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Finds unusual days, line by line. Pure calculation, no database: easy to test.
 *
 * <p>Each day of a line is compared with the same line's previous working days (its "normal"):
 * the median of those days, and their typical spread (median absolute deviation). A day is flagged
 * when it is worse than the median by both a practical amount ({@link Metric#minDeviation}) and
 * several typical spreads ({@link AnomalyProperties#attentionScore}). Comparing a line with
 * itself means a line that is always a bit weaker is not flagged every day: the targets already
 * show that; anomalies show what changed. See docs/anomalies.md.
 */
public final class AnomalyDetector {

    /** Makes the median absolute deviation comparable with a standard deviation. */
    private static final double MAD_SCALE = 1.4826;
    private static final Formats FMT = new Formats();

    private AnomalyDetector() {
    }

    /**
     * @param production rows of the period and of the days before it (the history)
     * @param defects    defect rows of the same days, used to name the main defect type; may be empty
     * @return anomalies of the days between {@code from} and {@code to}, most recent and most severe first
     */
    public static List<Anomaly> detect(List<ProductionRecord> production, List<DefectRecord> defects,
                                       LocalDate from, LocalDate to, AnomalyProperties settings) {
        Map<String, TreeMap<LocalDate, List<ProductionRecord>>> byLine = production.stream()
                .collect(Collectors.groupingBy(ProductionRecord::line, TreeMap::new,
                        Collectors.groupingBy(ProductionRecord::date, TreeMap::new, Collectors.toList())));

        List<Anomaly> result = new ArrayList<>();
        byLine.forEach((line, days) -> {
            List<LocalDate> dates = new ArrayList<>(days.keySet());
            for (int i = 0; i < dates.size(); i++) {
                LocalDate day = dates.get(i);
                if (day.isBefore(from) || day.isAfter(to) || i < settings.minHistory()) {
                    continue;
                }
                List<Figures> history = dates.subList(Math.max(0, i - settings.window()), i).stream()
                        .map(d -> Figures.of(days.get(d))).toList();
                result.addAll(checkDay(line, day, days.get(day), history, defects, settings));
            }
        });
        result.sort(Comparator.comparing(Anomaly::date).reversed()
                .thenComparing(Anomaly::severity)
                .thenComparing(Comparator.comparingDouble(Anomaly::score).reversed())
                .thenComparing(Anomaly::line));
        return result;
    }

    private record Finding(Metric metric, Severity severity, double value, double usual, double score) {
    }

    private static List<Anomaly> checkDay(String line, LocalDate day, List<ProductionRecord> rows,
                                          List<Figures> history, List<DefectRecord> defects,
                                          AnomalyProperties settings) {
        Figures today = Figures.of(rows);
        Map<Metric, Finding> findings = new EnumMap<>(Metric.class);
        for (Metric metric : Metric.values()) {
            Finding finding = check(metric, today, history, settings);
            if (finding != null) {
                findings.put(metric, finding);
            }
        }
        // A breakdown lowers the output too: report it once, as downtime, with the output loss as its effect
        Finding achievement = findings.get(Metric.ACHIEVEMENT);
        if (achievement != null && findings.containsKey(Metric.DOWNTIME)) {
            findings.remove(Metric.ACHIEVEMENT);
        }

        List<Anomaly> anomalies = new ArrayList<>();
        findings.values().forEach(f -> {
            Shift worst = worstShift(f.metric(), rows);
            String shift = worst == null ? null : worst.label();
            String[] explanation = explain(f.metric(), line, day, shift, rows, worst, defects, achievement);
            anomalies.add(new Anomaly(day, line, f.metric(), f.severity(), f.value(), f.usual(), f.score(),
                    shift, explanation[0], explanation[1]));
        });
        return anomalies;
    }

    private static Finding check(Metric metric, Figures today, List<Figures> history, AnomalyProperties settings) {
        Double value = metric.value(today);
        double[] past = history.stream().map(metric::value).filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue).toArray();
        if (value == null || past.length < settings.minHistory()) {
            return null;
        }
        double median = median(past);
        double spread = Math.max(MAD_SCALE * median(Arrays.stream(past).map(v -> Math.abs(v - median)).toArray()),
                metric.minSpread());
        double worse = metric.higherIsWorse() ? value - median : median - value;
        if (worse < metric.minDeviation()) {
            return null;
        }
        double score = worse / spread;
        if (score < settings.attentionScore()) {
            return null;
        }
        Severity severity = score >= settings.criticalScore() ? Severity.CRITIQUE : Severity.ATTENTION;
        return new Finding(metric, severity, value, median, score);
    }

    /** The shift with the worst value of the day for this metric. */
    private static Shift worstShift(Metric metric, List<ProductionRecord> rows) {
        Map<Shift, Figures> byShift = new TreeMap<>();
        rows.stream().collect(Collectors.groupingBy(ProductionRecord::shift))
                .forEach((shift, list) -> byShift.put(shift, Figures.of(list)));
        Comparator<Map.Entry<Shift, Figures>> byValue = Comparator.comparingDouble(e -> {
            Double v = metric.value(e.getValue());
            return v == null ? 0 : v;
        });
        return byShift.entrySet().stream()
                .filter(e -> metric.value(e.getValue()) != null)
                .max(metric.higherIsWorse() ? byValue : byValue.reversed())
                .map(Map.Entry::getKey).orElse(null);
    }

    /** {cause, recommendation} in French, from what the data shows. */
    private static String[] explain(Metric metric, String line, LocalDate day, String shift,
                                    List<ProductionRecord> rows, Shift worst, List<DefectRecord> defects,
                                    Finding achievement) {
        String team = shift == null ? "" : " (équipe " + shift + ")";
        return switch (metric) {
            case DOWNTIME -> {
                long shiftDowntime = rows.stream().filter(r -> r.shift() == worst).mapToLong(ProductionRecord::downtimeMin).sum();
                String cause = "Équipe " + shift + " : " + FMT.num(shiftDowntime) + " min d’arrêt";
                if (achievement != null) {
                    cause += " ; réalisation " + Metric.ACHIEVEMENT.format(achievement.value())
                             + " au lieu de " + Metric.ACHIEVEMENT.format(achievement.usual());
                }
                yield new String[]{cause, "Identifier la cause de l’arrêt sur " + line + team
                        + " et vérifier avec la maintenance qu’elle est résolue."};
            }
            case ACHIEVEMENT -> new String[]{"Sans arrêt anormal : la cadence a baissé",
                    "Vérifier l’approvisionnement, l’effectif et les réglages sur " + line + team + "."};
            case DEFECT_RATE -> {
                Map<String, long[]> byType = new LinkedHashMap<>();
                Map<String, String> stations = new LinkedHashMap<>();
                long total = 0;
                for (DefectRecord d : defects) {
                    if (d.date().equals(day) && d.line().equals(line)) {
                        byType.computeIfAbsent(d.defectType(), k -> new long[1])[0] += d.count();
                        stations.putIfAbsent(d.defectType(), d.station());
                        total += d.count();
                    }
                }
                if (total == 0) {
                    yield new String[]{"Détail des défauts non disponible",
                            "Analyser les défauts de " + line + team + " (fichier des défauts à importer)."};
                }
                Map.Entry<String, long[]> top = byType.entrySet().stream()
                        .max(Comparator.comparingLong(e -> e.getValue()[0])).orElseThrow();
                String type = top.getKey();
                String station = stations.get(type);
                yield new String[]{type + " (" + station + ") : " + FMT.pct((double) top.getValue()[0] / total, 0)
                                   + " des défauts",
                        "Contrôler le poste « " + station + " » de " + line + team + " : " + type.toLowerCase()
                        + " (outillage, réglage, formation)."};
            }
        };
    }

    static double median(double[] values) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        int n = sorted.length;
        return n % 2 == 1 ? sorted[n / 2] : (sorted[n / 2 - 1] + sorted[n / 2]) / 2;
    }
}
