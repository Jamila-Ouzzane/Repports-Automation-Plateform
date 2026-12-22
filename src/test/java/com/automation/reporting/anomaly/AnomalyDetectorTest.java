package com.automation.reporting.anomaly;

import static org.assertj.core.api.Assertions.assertThat;

import com.automation.reporting.anomaly.Anomaly.Severity;
import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.data.Shift;
import com.automation.reporting.generator.SyntheticDataFactory;
import com.automation.reporting.generator.SyntheticDataFactory.SimulatedData;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnomalyDetectorTest {

    private static final AnomalyProperties SETTINGS = AnomalyProperties.defaults();
    private static final LocalDate START = LocalDate.of(2026, 11, 2);

    /** 30 days of one line, three shifts, with small day-to-day variations. */
    private static List<ProductionRecord> normalDays(String line, int days) {
        List<ProductionRecord> rows = new ArrayList<>();
        for (int d = 0; d < days; d++) {
            for (Shift shift : Shift.values()) {
                int produced = 400 + (d % 3) * 3;      // 400..406 of 410
                int defects = 4 + (d % 2);             // about 1.0–1.25 %
                int downtime = 10 + (d % 4) * 3;       // 10..19 min
                rows.add(new ProductionRecord(START.plusDays(d), shift, line, "PRJ", "REF", 410, produced, defects, downtime));
            }
        }
        return rows;
    }

    private static List<ProductionRecord> replaceDay(List<ProductionRecord> rows, LocalDate day, Shift shift,
                                                     int produced, int defects, int downtime) {
        return rows.stream().map(r -> r.date().equals(day) && r.shift() == shift
                ? new ProductionRecord(day, shift, r.line(), r.project(), r.reference(), r.qtyTarget(), produced, defects, downtime)
                : r).toList();
    }

    @Test
    void normalDaysGiveNoAnomaly() {
        List<Anomaly> anomalies = AnomalyDetector.detect(normalDays("L01", 30), List.of(),
                START, START.plusDays(29), SETTINGS);

        assertThat(anomalies).isEmpty();
    }

    @Test
    void qualityIncidentIsFlaggedWithItsMainDefectAndStation() {
        LocalDate day = START.plusDays(25);
        List<ProductionRecord> rows = replaceDay(normalDays("L05", 30), day, Shift.NUIT, 400, 24, 12);
        List<DefectRecord> defects = List.of(
                new DefectRecord(day, Shift.NUIT, "L05", "REF", "Mauvais sertissage", "Test électrique", 18),
                new DefectRecord(day, Shift.NUIT, "L05", "REF", "Clip manquant", "Contrôle visuel", 6));

        List<Anomaly> anomalies = AnomalyDetector.detect(rows, defects, START, START.plusDays(29), SETTINGS);

        assertThat(anomalies).hasSize(1);
        Anomaly a = anomalies.getFirst();
        assertThat(a.date()).isEqualTo(day);
        assertThat(a.line()).isEqualTo("L05");
        assertThat(a.metric()).isEqualTo(Metric.DEFECT_RATE);
        assertThat(a.shift()).isEqualTo("Nuit");
        assertThat(a.value()).isGreaterThan(a.usual());
        assertThat(a.cause()).contains("Mauvais sertissage", "Test électrique", "75 %");
        assertThat(a.recommendation()).contains("Test électrique", "L05", "Nuit");
    }

    @Test
    void breakdownIsReportedOnceAsDowntimeWithTheOutputLoss() {
        LocalDate day = START.plusDays(20);
        List<ProductionRecord> rows = replaceDay(normalDays("L03", 30), day, Shift.MATIN, 250, 3, 170);

        List<Anomaly> anomalies = AnomalyDetector.detect(rows, List.of(), START, START.plusDays(29), SETTINGS);

        assertThat(anomalies).hasSize(1);
        Anomaly a = anomalies.getFirst();
        assertThat(a.metric()).isEqualTo(Metric.DOWNTIME);
        assertThat(a.severity()).isEqualTo(Severity.CRITIQUE);
        assertThat(a.shift()).isEqualTo("Matin");
        assertThat(a.cause()).contains("170 min", "réalisation");
        assertThat(a.valueText()).endsWith("min");
    }

    @Test
    void outputDropWithoutStopIsReportedAsAchievement() {
        LocalDate day = START.plusDays(22);
        List<ProductionRecord> rows = replaceDay(normalDays("L02", 30), day, Shift.APRES_MIDI, 300, 3, 12);

        List<Anomaly> anomalies = AnomalyDetector.detect(rows, List.of(), START, START.plusDays(29), SETTINGS);

        assertThat(anomalies).extracting(Anomaly::metric).containsExactly(Metric.ACHIEVEMENT);
        assertThat(anomalies.getFirst().shift()).isEqualTo("Après-midi");
    }

    @Test
    void daysWithoutEnoughHistoryAreNotChecked() {
        LocalDate day = START.plusDays(3);
        List<ProductionRecord> rows = replaceDay(normalDays("L01", 30), day, Shift.MATIN, 200, 3, 200);

        assertThat(AnomalyDetector.detect(rows, List.of(), START, START.plusDays(29), SETTINGS)).isEmpty();
    }

    @Test
    void onlyTheRequestedPeriodIsReported() {
        LocalDate day = START.plusDays(20);
        List<ProductionRecord> rows = replaceDay(normalDays("L03", 30), day, Shift.MATIN, 250, 3, 170);

        assertThat(AnomalyDetector.detect(rows, List.of(), START.plusDays(21), START.plusDays(29), SETTINGS)).isEmpty();
    }

    @Test
    void simulatedPlantRaisesFewAnomaliesAndMostRecentFirst() {
        LocalDate from = LocalDate.of(2026, 9, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);
        SimulatedData data = new SyntheticDataFactory(42).generate(from.minusDays(40), to);

        List<Anomaly> anomalies = AnomalyDetector.detect(data.production(), data.defects(), from, to, SETTINGS);

        long lineDays = data.production().stream()
                .filter(r -> !r.date().isBefore(from))
                .map(r -> r.line() + r.date()).distinct().count();
        // The simulation puts a breakdown on ~3 % of shifts and a quality incident on ~2 %, i.e. one of
        // them on ~15 % of line-days: those days are flagged, ordinary days are not
        assertThat(anomalies).isNotEmpty();
        assertThat(anomalies.size()).isLessThan((int) (lineDays * 0.20));        assertThat(anomalies).isSortedAccordingTo((a, b) -> b.date().compareTo(a.date()));
    }

    @Test
    void medianOfEvenAndOddCounts() {
        assertThat(AnomalyDetector.median(new double[]{3, 1, 2})).isEqualTo(2);
        assertThat(AnomalyDetector.median(new double[]{4, 1, 3, 2})).isEqualTo(2.5);
    }
}
