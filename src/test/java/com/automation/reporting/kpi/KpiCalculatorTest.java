package com.automation.reporting.kpi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.data.Shift;
import com.automation.reporting.generator.SyntheticDataFactory;
import com.automation.reporting.kpi.KpiReport.DefectShare;
import com.automation.reporting.kpi.KpiReport.Group;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class KpiCalculatorTest {

    private static final KpiThresholds THRESHOLDS = new KpiThresholds(0.95, 0.985);
    private static final LocalDate MON_2_NOV = LocalDate.of(2026, 11, 2);
    private static final LocalDate MON_9_NOV = LocalDate.of(2026, 11, 9);

    /*
     *  date    shift  line  target  produced  defects  downtime
     *  02/11   Matin  L01     400      380        4       24
     *  02/11   Nuit   L01     400      360        9       48
     *  02/11   Matin  L02     500      500        2        0
     *  09/11   Matin  L02     500      490        0        0
     *  total                 1800     1730       15       72
     */
    private static final List<ProductionRecord> PRODUCTION = List.of(
            row(MON_2_NOV, Shift.MATIN, "L01", "P1", 400, 380, 4, 24),
            row(MON_2_NOV, Shift.NUIT, "L01", "P1", 400, 360, 9, 48),
            row(MON_2_NOV, Shift.MATIN, "L02", "P2", 500, 500, 2, 0),
            row(MON_9_NOV, Shift.MATIN, "L02", "P2", 500, 490, 0, 0));

    private static final List<DefectRecord> DEFECTS = List.of(
            defect(MON_2_NOV, "L01", "Mauvais sertissage", "Test électrique", 6),
            defect(MON_2_NOV, "L01", "Clip manquant", "Contrôle visuel", 3),
            defect(MON_2_NOV, "L02", "Fil inversé", "Test électrique", 6));

    private static KpiReport calculate(List<ProductionRecord> production, List<DefectRecord> defects,
                                       Granularity granularity) {
        return KpiCalculator.calculate(production, defects, MON_2_NOV, MON_9_NOV, granularity, THRESHOLDS);
    }

    @Test
    void totalsAndRates() {
        Figures t = calculate(PRODUCTION, DEFECTS, Granularity.DAY).total();

        assertThat(t.produced()).isEqualTo(1730);
        assertThat(t.target()).isEqualTo(1800);
        assertThat(t.defects()).isEqualTo(15);
        assertThat(t.downtimeMin()).isEqualTo(72);
        assertThat(t.shifts()).isEqualTo(4);
        assertThat(t.gap()).isEqualTo(-70);
        assertThat(t.achievementRate()).isCloseTo(1730.0 / 1800, within(1e-9));
        assertThat(t.defectRate()).isCloseTo(15.0 / 1730, within(1e-9));
        assertThat(t.qualityRate()).isCloseTo(1 - 15.0 / 1730, within(1e-9));
        assertThat(t.ppm()).isCloseTo(15.0 / 1730 * 1_000_000, within(1e-6));
        // 72 min of downtime over 4 shifts x 480 min
        assertThat(t.availabilityRate()).isCloseTo(1 - 72.0 / 1920, within(1e-9));
    }

    @Test
    void ratesAreNullWhenTheyCannotBeComputed() {
        Figures none = Figures.EMPTY;
        assertThat(none.achievementRate()).isNull();
        assertThat(none.qualityRate()).isNull();
        assertThat(none.ppm()).isNull();
        assertThat(none.availabilityRate()).isNull();

        Figures stopped = Figures.of(List.of(row(MON_2_NOV, Shift.MATIN, "L01", "P1", 400, 0, 0, 480)));
        assertThat(stopped.achievementRate()).isZero();
        assertThat(stopped.qualityRate()).isNull();
        assertThat(stopped.availabilityRate()).isZero();
    }

    @Test
    void figuresByLineShiftAndProject() {
        KpiReport report = calculate(PRODUCTION, DEFECTS, Granularity.DAY);

        assertThat(report.byLine()).extracting(Group::key).containsExactly("L01", "L02");
        assertThat(report.byLine().get(0).figures().produced()).isEqualTo(740);
        assertThat(report.byLine().get(1).figures().produced()).isEqualTo(990);

        assertThat(report.byShift()).extracting(Group::label).containsExactly("Matin", "Nuit");
        assertThat(report.byShift().get(0).figures().shifts()).isEqualTo(3);

        assertThat(report.byProject()).extracting(Group::key).containsExactly("P1", "P2");
    }

    @Test
    void linesBelowTargetNeedAttention() {
        KpiReport report = calculate(PRODUCTION, DEFECTS, Granularity.DAY);

        // L01: 740 / 800 = 92.5 % < 95 %; L02: 99 % achievement, 99.8 % quality
        assertThat(report.linesNeedingAttention()).extracting(Group::key).containsExactly("L01");
    }

    @Test
    void trendByDayWeekAndMonth() {
        assertThat(calculate(PRODUCTION, DEFECTS, Granularity.DAY).trend())
                .extracting(KpiReport.Period::label).containsExactly("02/11/2026", "09/11/2026");
        assertThat(calculate(PRODUCTION, DEFECTS, Granularity.WEEK).trend())
                .extracting(KpiReport.Period::label).containsExactly("S45 2026", "S46 2026");

        List<KpiReport.Period> months = calculate(PRODUCTION, DEFECTS, Granularity.MONTH).trend();
        assertThat(months).extracting(KpiReport.Period::label).containsExactly("novembre 2026");
        assertThat(months.getFirst().figures().produced()).isEqualTo(1730);
    }

    @Test
    void rowsOutsideThePeriodAreIgnored() {
        List<ProductionRecord> withExtra = new java.util.ArrayList<>(PRODUCTION);
        withExtra.add(row(MON_9_NOV.plusDays(1), Shift.MATIN, "L01", "P1", 400, 400, 0, 0));

        assertThat(calculate(withExtra, DEFECTS, Granularity.DAY).total().produced()).isEqualTo(1730);
    }

    @Test
    void defectParetoIsSortedWithCumulativeShare() {
        List<DefectShare> pareto = calculate(PRODUCTION, DEFECTS, Granularity.DAY).defectPareto();

        // Ties are sorted by name: "Fil inversé" before "Mauvais sertissage"
        assertThat(pareto).extracting(DefectShare::defectType)
                .containsExactly("Fil inversé", "Mauvais sertissage", "Clip manquant");
        assertThat(pareto).extracting(DefectShare::share).containsExactly(0.4, 0.4, 0.2);
        assertThat(pareto.get(1).cumulativeShare()).isCloseTo(0.8, within(1e-9));
        assertThat(pareto.get(2).cumulativeShare()).isCloseTo(1.0, within(1e-9));
        assertThat(pareto.get(2).station()).isEqualTo("Contrôle visuel");
    }

    @Test
    void detectsWhenTheTwoFilesDisagree() {
        assertThat(calculate(PRODUCTION, DEFECTS, Granularity.DAY).defectFilesDisagree()).isFalse();
        assertThat(calculate(PRODUCTION, DEFECTS.subList(0, 2), Granularity.DAY).defectFilesDisagree()).isTrue();
        // No defect file imported: nothing to compare
        assertThat(calculate(PRODUCTION, List.of(), Granularity.DAY).defectFilesDisagree()).isFalse();
    }

    @Test
    void emptyPeriodHasNoData() {
        KpiReport report = calculate(List.of(), List.of(), Granularity.DAY);

        assertThat(report.hasData()).isFalse();
        assertThat(report.byLine()).isEmpty();
        assertThat(report.trend()).isEmpty();
        assertThat(report.defectPareto()).isEmpty();
    }

    @Test
    void groupTotalsAddUpOnSimulatedData() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);
        var data = new SyntheticDataFactory(42).generate(from, to);
        KpiReport report = KpiCalculator.calculate(data.production(), data.defects(), from, to,
                Granularity.WEEK, THRESHOLDS);

        long total = report.total().produced();
        assertThat(report.byLine().stream().mapToLong(g -> g.figures().produced()).sum()).isEqualTo(total);
        assertThat(report.byShift().stream().mapToLong(g -> g.figures().produced()).sum()).isEqualTo(total);
        assertThat(report.trend().stream().mapToLong(p -> p.figures().produced()).sum()).isEqualTo(total);
        assertThat(report.defectDetailTotal()).isEqualTo(report.total().defects());
        assertThat(report.defectFilesDisagree()).isFalse();
    }

    @Test
    void serviceFiltersOnOneLine() {
        com.automation.reporting.data.ProductionDataSource source = new com.automation.reporting.data.ProductionDataSource() {
            public List<ProductionRecord> fetchProduction(LocalDate from, LocalDate to) {
                return PRODUCTION;
            }

            public List<DefectRecord> fetchDefects(LocalDate from, LocalDate to) {
                return DEFECTS;
            }

            public java.util.Optional<LocalDate> latestDate() {
                return java.util.Optional.of(MON_9_NOV);
            }
        };
        KpiService service = new KpiService(source, THRESHOLDS);

        KpiReport l02 = service.compute(MON_2_NOV, MON_9_NOV, Granularity.DAY, "L02");
        assertThat(l02.total().produced()).isEqualTo(990);
        assertThat(l02.defectDetailTotal()).isEqualTo(6);
        assertThat(service.compute(MON_2_NOV, MON_9_NOV, Granularity.DAY, " ").total().produced()).isEqualTo(1730);
        assertThat(service.lines(MON_2_NOV, MON_9_NOV)).containsExactly("L01", "L02");
    }

    private static ProductionRecord row(LocalDate date, Shift shift, String line, String project,
                                        int target, int produced, int defects, int downtime) {
        return new ProductionRecord(date, shift, line, project, "REF", target, produced, defects, downtime);
    }

    private static DefectRecord defect(LocalDate date, String line, String type, String station, int count) {
        return new DefectRecord(date, Shift.MATIN, line, "REF", type, station, count);
    }
}
