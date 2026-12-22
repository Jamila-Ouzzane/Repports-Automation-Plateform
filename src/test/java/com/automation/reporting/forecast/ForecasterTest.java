package com.automation.reporting.forecast;

import static org.assertj.core.api.Assertions.assertThat;

import com.automation.reporting.anomaly.Metric;
import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.data.Shift;
import com.automation.reporting.forecast.Trend.Point;
import com.automation.reporting.forecast.Trend.Status;
import com.automation.reporting.generator.SyntheticDataFactory;
import com.automation.reporting.generator.SyntheticDataFactory.SimulatedData;
import com.automation.reporting.kpi.KpiThresholds;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import org.junit.jupiter.api.Test;

class ForecasterTest {

    private static final KpiThresholds THRESHOLDS = new KpiThresholds(0.95, 0.985);
    private static final ForecastProperties SETTINGS = ForecastProperties.defaults();
    /** Monday 2 November 2026. */
    private static final LocalDate START = LocalDate.of(2026, 11, 2);

    /** Working days from START (Sundays skipped). */
    private static List<LocalDate> workingDays(int count) {
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate d = START; days.size() < count; d = d.plusDays(1)) {
            if (d.getDayOfWeek() != DayOfWeek.SUNDAY) {
                days.add(d);
            }
        }
        return days;
    }

    /** One row per day (one shift) of 1000 parts target; produced and defects given per day index. */
    private static List<ProductionRecord> line(String line, List<LocalDate> days, IntUnaryOperator produced,
                                               IntUnaryOperator defects) {
        List<ProductionRecord> rows = new ArrayList<>();
        for (int i = 0; i < days.size(); i++) {
            rows.add(new ProductionRecord(days.get(i), Shift.MATIN, line, "PRJ", "REF", 1000,
                    produced.applyAsInt(i), defects.applyAsInt(i), 10));
        }
        return rows;
    }

    /** Small regular day-to-day variation, like real data. */
    private static int wobble(int i) {
        return new int[]{0, 2, -1, 1, -2}[i % 5];
    }

    @Test
    void stableLineHasNoForecastAlert() {
        List<LocalDate> days = workingDays(15);
        List<ProductionRecord> rows = line("L01", days, i -> 980 + 3 * wobble(i), i -> 10 + wobble(i));

        assertThat(Forecaster.forecast(rows, List.of(), days.getLast(), THRESHOLDS, SETTINGS)).isEmpty();
    }

    @Test
    void risingDefectsWarnBeforeTheLimitWithTheDefectThatIncreases() {
        List<LocalDate> days = workingDays(15);
        // 0.5 % rising by 0.06 point a day: 1.34 % on the last day, beyond 1.5 % within 5 days
        List<ProductionRecord> rows = line("L07", days, i -> 1000, i -> 5 + (int) Math.round(0.6 * i) + (i % 2));
        List<DefectRecord> defects = new ArrayList<>();
        for (int i = 0; i < days.size(); i++) {
            defects.add(new DefectRecord(days.get(i), Shift.MATIN, "L07", "REF", "Clip manquant", "Contrôle visuel", 4));
            defects.add(new DefectRecord(days.get(i), Shift.MATIN, "L07", "REF", "Mauvais sertissage", "Test électrique",
                    1 + (int) Math.round(0.6 * i) + (i % 2)));
        }

        List<Trend> trends = Forecaster.forecast(rows, defects, days.getLast(), THRESHOLDS, SETTINGS);

        assertThat(trends).hasSize(1);
        Trend t = trends.getFirst();
        assertThat(t.metric()).isEqualTo(Metric.DEFECT_RATE);
        assertThat(t.status()).isEqualTo(Status.CIBLE_MENACEE);
        assertThat(t.current()).isLessThan(0.015);
        assertThat(t.forecast()).isGreaterThan(0.015);
        assertThat(t.crossing()).isAfter(days.getLast());
        assertThat(t.perDay()).isPositive();
        assertThat(t.cause()).contains("Mauvais sertissage", "Test électrique");
        assertThat(t.recommendation()).contains("Test électrique", "L07", "avant le");
        assertThat(t.history()).hasSize(15);
        assertThat(t.projection()).hasSize(SETTINGS.horizon());
    }

    @Test
    void lineAlreadyBelowTargetAndFallingIsDegrading() {
        List<LocalDate> days = workingDays(15);
        // 94 % falling by 0.5 point a day
        List<ProductionRecord> rows = line("L01", days, i -> 940 - 5 * i + wobble(i), i -> 10);

        List<Trend> trends = Forecaster.forecast(rows, List.of(), days.getLast(), THRESHOLDS, SETTINGS);

        assertThat(trends).singleElement().satisfies(t -> {
            assertThat(t.metric()).isEqualTo(Metric.ACHIEVEMENT);
            assertThat(t.status()).isEqualTo(Status.DEGRADATION);
            assertThat(t.crossing()).isNull();
            assertThat(t.perDayText()).startsWith("−0,5");
            assertThat(t.recommendation()).contains("L01", "dès que possible");
        });
    }

    @Test
    void improvingLineIsNotReported() {
        List<LocalDate> days = workingDays(15);
        List<ProductionRecord> rows = line("L02", days, i -> 900 + 5 * i, i -> 20 - i);

        assertThat(Forecaster.forecast(rows, List.of(), days.getLast(), THRESHOLDS, SETTINGS)).isEmpty();
    }

    @Test
    void oneBadDayDoesNotMakeATrend() {
        List<LocalDate> days = workingDays(15);
        List<ProductionRecord> rows = line("L03", days, i -> i == 13 ? 600 : 980 + 3 * wobble(i), i -> i == 13 ? 60 : 10);

        assertThat(Forecaster.forecast(rows, List.of(), days.getLast(), THRESHOLDS, SETTINGS)).isEmpty();
    }

    @Test
    void notEnoughHistoryGivesNoForecast() {
        List<LocalDate> days = workingDays(6);
        List<ProductionRecord> rows = line("L01", days, i -> 990 - 20 * i, i -> 10);

        assertThat(Forecaster.forecast(rows, List.of(), days.getLast(), THRESHOLDS, SETTINGS)).isEmpty();
    }

    @Test
    void forecastDaysSkipSundays() {
        assertThat(Forecaster.nextWorkingDay(LocalDate.of(2026, 11, 7))).isEqualTo(LocalDate.of(2026, 11, 9));
        List<LocalDate> days = workingDays(15);
        List<ProductionRecord> rows = line("L01", days, i -> 940 - 5 * i, i -> 10);

        List<Point> projection = Forecaster.forecast(rows, List.of(), days.getLast(), THRESHOLDS, SETTINGS)
                .getFirst().projection();
        assertThat(projection).extracting(Point::date).noneMatch(d -> d.getDayOfWeek() == DayOfWeek.SUNDAY)
                .allMatch(d -> d.isAfter(days.getLast()));
    }

    @Test
    void theilSenIgnoresAnOutlier() {
        List<double[]> points = List.of(new double[]{0, 1}, new double[]{1, 2}, new double[]{2, 3},
                new double[]{3, 40}, new double[]{4, 5});
        assertThat(Forecaster.theilSenSlope(points)).isEqualTo(1.0);
    }

    /**
     * On the simulated plant, the two real drifts (tool wear on L07, slowdown of L01) are found, the
     * L07 one before it crosses the limit, and other lines raise few alerts.
     */
    @Test
    void simulatedPlantFindsTheWearAndRaisesFewFalseAlerts() {
        SimulatedData data = new SyntheticDataFactory(42).generate(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 11, 30));
        int runs = 0;
        int l07Warnings = 0;
        int l01Found = 0;
        int falseAlerts = 0;
        for (LocalDate day = LocalDate.of(2026, 9, 1); !day.isAfter(LocalDate.of(2026, 11, 30)); day = day.plusDays(1)) {
            if (day.getDayOfWeek() == DayOfWeek.SUNDAY) {
                continue;
            }
            runs++;
            LocalDate last = day;
            List<ProductionRecord> upToDay = data.production().stream().filter(r -> !r.date().isAfter(last)).toList();
            for (Trend t : Forecaster.forecast(upToDay, data.defects(), day, THRESHOLDS, SETTINGS)) {
                boolean l07 = t.line().equals("L07") && t.metric() == Metric.DEFECT_RATE;
                boolean l01 = t.line().equals("L01") && t.metric() == Metric.ACHIEVEMENT;
                if (l07 && t.threatened()) {
                    l07Warnings++;
                }
                if (l01) {
                    l01Found++;
                }
                if (!l07 && !l01) {
                    falseAlerts++;
                }
            }
        }
        assertThat(l07Warnings).isGreaterThanOrEqualTo(3);
        assertThat(l01Found).isGreaterThanOrEqualTo(10);
        // 14 other line × indicator pairs per run: well under one false alert per run on average
        assertThat((double) falseAlerts / runs).isLessThan(0.4);
    }
}
