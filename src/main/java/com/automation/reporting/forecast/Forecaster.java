package com.automation.reporting.forecast;

import com.automation.reporting.anomaly.Metric;
import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.forecast.Trend.Point;
import com.automation.reporting.forecast.Trend.Status;
import com.automation.reporting.kpi.Figures;
import com.automation.reporting.kpi.KpiThresholds;
import com.automation.reporting.web.Formats;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Forecasts where each line's achievement and defect rate are heading. Pure calculation, no
 * database: easy to test.
 *
 * <p>For each line, the trend of its last working days is measured with a robust straight line
 * (Theil–Sen: the median of the slopes between every pair of days, so one incident does not bend
 * it). The line is reported only when the trend is clearly larger than the day-to-day noise, and the
 * trend is extended over the next working days to see if and when the target will be missed.
 * See docs/previsions.md.
 */
public final class Forecaster {

    /** Indicators forecast: the two with a target. */
    static final List<Metric> METRICS = List.of(Metric.ACHIEVEMENT, Metric.DEFECT_RATE);

    private static final double MAD_SCALE = 1.4826;
    private static final double SIGNIFICANCE = 3;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM");
    private static final Formats FMT = new Formats();

    private Forecaster() {
    }

    /**
     * @param production rows up to {@code lastDay} (at least the trend window)
     * @param defects    defect rows of the same days, used to name the defect type that increases; may be empty
     * @param lastDay    the most recent day with data: forecasts start the next working day
     * @return lines getting worse, the most urgent first
     */
    public static List<Trend> forecast(List<ProductionRecord> production, List<DefectRecord> defects,
                                       LocalDate lastDay, KpiThresholds thresholds, ForecastProperties settings) {
        Map<String, TreeMap<LocalDate, List<ProductionRecord>>> byLine = production.stream()
                .filter(r -> !r.date().isAfter(lastDay))
                .collect(Collectors.groupingBy(ProductionRecord::line, TreeMap::new,
                        Collectors.groupingBy(ProductionRecord::date, TreeMap::new, Collectors.toList())));

        List<Trend> result = new ArrayList<>();
        byLine.forEach((line, days) -> {
            List<LocalDate> dates = new ArrayList<>(days.keySet());
            dates = dates.subList(Math.max(0, dates.size() - settings.window()), dates.size());
            if (dates.size() < settings.minHistory()) {
                return;
            }
            List<Figures> figures = dates.stream().map(d -> Figures.of(days.get(d))).toList();
            for (Metric metric : METRICS) {
                Trend trend = trend(line, metric, dates, figures, defects, lastDay, thresholds, settings);
                if (trend != null) {
                    result.add(trend);
                }
            }
        });
        result.sort(Comparator.comparing(Trend::status)
                .thenComparing(t -> t.crossing() == null ? LocalDate.MAX : t.crossing())
                .thenComparing(Comparator.comparingDouble((Trend t) -> Math.abs(t.perDay() / t.limit())).reversed())
                .thenComparing(Trend::line));
        return result;
    }

    private static Trend trend(String line, Metric metric, List<LocalDate> dates, List<Figures> figures,
                               List<DefectRecord> defects, LocalDate lastDay, KpiThresholds thresholds,
                               ForecastProperties settings) {
        List<double[]> points = new ArrayList<>();   // {x = working-day index, y}
        List<Point> history = new ArrayList<>();
        for (int i = 0; i < dates.size(); i++) {
            Double y = metric.value(figures.get(i));
            if (y != null) {
                points.add(new double[]{i, y});
                history.add(new Point(dates.get(i), y));
            }
        }
        if (points.size() < settings.minHistory()) {
            return null;
        }

        double slope = theilSenSlope(points);
        double intercept = median(points.stream().mapToDouble(p -> p[1] - slope * p[0]).toArray());
        double noise = Math.max(MAD_SCALE * median(points.stream()
                .mapToDouble(p -> Math.abs(p[1] - (intercept + slope * p[0]))).toArray()), noiseFloor(metric));
        int last = dates.size() - 1;
        double change = slope * last;
        double worse = metric.higherIsWorse() ? change : -change;
        // With 15 days, the change measured on pure noise has a spread of about 0.85 × noise:
        // 3 × noise keeps false alarms rare
        if (worse < Math.max(SIGNIFICANCE * noise, minChange(metric))) {
            return null;
        }

        double limit = metric == Metric.ACHIEVEMENT ? thresholds.achievementTarget() : 1 - thresholds.qualityTarget();
        double current = clamp(metric, intercept + slope * last);
        List<Point> projection = new ArrayList<>();
        LocalDate day = lastDay;
        LocalDate crossing = null;
        for (int k = 1; k <= settings.horizon(); k++) {
            day = nextWorkingDay(day);
            double value = clamp(metric, intercept + slope * (last + k));
            projection.add(new Point(day, value));
            if (crossing == null && beyond(metric, value, limit)) {
                crossing = day;
            }
        }
        boolean beyondToday = beyond(metric, current, limit);
        Status status = !beyondToday && crossing != null ? Status.CIBLE_MENACEE : Status.DEGRADATION;
        if (beyondToday) {
            crossing = null;
        }
        String[] explanation = explain(line, metric, dates, figures, defects, crossing);
        return new Trend(line, metric, status, current, projection.getLast().value(), slope, limit, crossing,
                history, projection, explanation[0], explanation[1]);
    }

    /** {cause, recommendation} in French, from what the data shows. */
    private static String[] explain(String line, Metric metric, List<LocalDate> dates, List<Figures> figures,
                                    List<DefectRecord> defects, LocalDate crossing) {
        String deadline = crossing == null ? "dès que possible" : "avant le " + crossing.format(DATE);
        int third = Math.max(1, dates.size() / 3);
        if (metric == Metric.ACHIEVEMENT) {
            double before = medianOf(figures.subList(0, third), Metric.DOWNTIME);
            double after = medianOf(figures.subList(figures.size() - third, figures.size()), Metric.DOWNTIME);
            if (after - before >= 20) {
                return new String[]{"Arrêts en hausse : " + FMT.num(Math.round(before)) + " → "
                                    + FMT.num(Math.round(after)) + " min par jour",
                        "Planifier une maintenance préventive sur " + line + " " + deadline + "."};
            }
            return new String[]{"Cadence en baisse sans hausse des arrêts",
                    "Vérifier l’usure et les réglages des machines de " + line + ", l’effectif et l’approvisionnement "
                    + deadline + "."};
        }

        // Defect rate: the defect type that increased most between the first and the last third
        LocalDate firstEnd = dates.get(third - 1);
        LocalDate lastStart = dates.get(dates.size() - third);
        Map<String, long[]> change = new HashMap<>();
        Map<String, String> stations = new HashMap<>();
        for (DefectRecord d : defects) {
            if (!d.line().equals(line) || d.date().isBefore(dates.getFirst()) || d.date().isAfter(dates.getLast())) {
                continue;
            }
            long[] counts = change.computeIfAbsent(d.defectType(), k -> new long[2]);
            if (!d.date().isAfter(firstEnd)) {
                counts[0] += d.count();
            } else if (!d.date().isBefore(lastStart)) {
                counts[1] += d.count();
            }
            stations.putIfAbsent(d.defectType(), d.station());
        }
        var top = change.entrySet().stream()
                .max(Comparator.comparingLong(e -> e.getValue()[1] - e.getValue()[0]));
        if (top.isEmpty() || top.get().getValue()[1] <= top.get().getValue()[0]) {
            return new String[]{"Taux de défaut en hausse",
                    "Analyser les défauts de " + line + " " + deadline + " (détail des défauts à importer)."};
        }
        String type = top.get().getKey();
        long[] counts = top.get().getValue();
        String station = stations.get(type);
        return new String[]{type + " en hausse (" + station + ") : " + FMT.num(counts[0]) + " → " + FMT.num(counts[1])
                            + " sur " + third + " jours",
                "Contrôler l’usure des outils et les réglages du poste « " + station + " » de " + line + " "
                + deadline + "."};
    }

    /** Median of the slopes between every pair of points. */
    static double theilSenSlope(List<double[]> points) {
        List<Double> slopes = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            for (int j = i + 1; j < points.size(); j++) {
                double dx = points.get(j)[0] - points.get(i)[0];
                if (dx != 0) {
                    slopes.add((points.get(j)[1] - points.get(i)[1]) / dx);
                }
            }
        }
        return median(slopes.stream().mapToDouble(Double::doubleValue).toArray());
    }

    static LocalDate nextWorkingDay(LocalDate day) {
        LocalDate next = day.plusDays(1);
        return next.getDayOfWeek() == DayOfWeek.SUNDAY ? next.plusDays(1) : next;
    }

    private static boolean beyond(Metric metric, double value, double limit) {
        return metric.higherIsWorse() ? value > limit : value < limit;
    }

    private static double clamp(Metric metric, double value) {
        return Math.clamp(value, 0, metric == Metric.ACHIEVEMENT ? 1.2 : 1);
    }

    /** Smallest noise assumed: very regular data must not make a tiny trend look significant. */
    private static double noiseFloor(Metric metric) {
        return metric == Metric.ACHIEVEMENT ? 0.01 : 0.001;
    }

    /** Smallest change over the window worth reporting. */
    private static double minChange(Metric metric) {
        return metric == Metric.ACHIEVEMENT ? 0.03 : 0.003;
    }

    private static double medianOf(List<Figures> figures, Metric metric) {
        return median(figures.stream().map(metric::value).filter(v -> v != null).mapToDouble(Double::doubleValue).toArray());
    }

    static double median(double[] values) {
        if (values.length == 0) {
            return 0;
        }
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        int n = sorted.length;
        return n % 2 == 1 ? sorted[n / 2] : (sorted[n / 2 - 1] + sorted[n / 2]) / 2;
    }
}
