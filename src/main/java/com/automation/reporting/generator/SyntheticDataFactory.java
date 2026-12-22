package com.automation.reporting.generator;

import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.data.Shift;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Simulates the production of a wiring harness plant.
 *
 * <p>All values are invented (the real data is confidential). The patterns are
 * chosen so that the dashboard and reports have something to show:
 * <ul>
 *   <li>8 lines, 3 shifts a day, no production on Sundays;</li>
 *   <li>most lines run close to target; L03 is weaker on output and L05 on quality;</li>
 *   <li>night shift about 3 points less efficient;</li>
 *   <li>downtime reduces output: 0–30 min per shift, and about 3% of shifts have a
 *       major breakdown (60–180 min);</li>
 *   <li>defect rate around 1.0–1.3% (1.9% on L05), with about 2% of shifts having a
 *       quality incident (4–6%);</li>
 *   <li>wear between maintenance stops, for the forecasts to find: on L07 the crimping tools wear
 *       over a 35-day cycle (defect rate from 0.5 % up to 2.1 %, then back), and L01 slows
 *       down over a 28-day cycle (output up to −9 %).</li>
 * </ul>
 * Each day uses its own random generator derived from the seed, so a given day
 * always gets the same values, whatever date range is requested.
 */
public class SyntheticDataFactory {

    public record SimulatedData(List<ProductionRecord> production, List<DefectRecord> defects) {
    }

    /**
     * @param performance usual output compared with target (1.03 = slightly above target when nothing stops, which
     *                    makes up for the usual small stops)
     * @param defectRate  usual share of defective parts
     */
    private record LineSetup(String line, String project, List<String> references, int baseTarget,
                             double performance, double defectRate) {
    }

    private record DefectType(String name, String station, int weight) {
    }

    /** Gradual drift between two maintenance stops: 0 just after maintenance, {@code max} just before the next. */
    private record Wear(String line, int cycleDays, double max) {
        double at(LocalDate day) {
            return max * Math.floorMod(day.toEpochDay(), cycleDays) / (cycleDays - 1);
        }
    }

    /** Extra defect rate (L07, crimping tools) and output loss (L01). */
    private static final Wear DEFECT_WEAR = new Wear("L07", 35, 0.016);
    private static final Wear SPEED_WEAR = new Wear("L01", 28, 0.09);

    static final int SHIFT_MINUTES = 480;

    private static final List<LineSetup> LINES = List.of(
            new LineSetup("L01", "PRJ-ALPHA", List.of("HRN-10234", "HRN-10235"), 460, 1.03, 0.012),
            new LineSetup("L02", "PRJ-ALPHA", List.of("HRN-10236", "HRN-10237"), 440, 1.04, 0.010),
            // Weaker line on output: older equipment, frequent small stops
            new LineSetup("L03", "PRJ-BRAVO", List.of("HRN-20410", "HRN-20411", "HRN-20415"), 400, 0.95, 0.012),
            new LineSetup("L04", "PRJ-BRAVO", List.of("HRN-20420", "HRN-20421"), 410, 1.03, 0.011),
            // Weaker line on quality: complex harness, more crimping defects
            new LineSetup("L05", "PRJ-CHARLIE", List.of("HRN-30101", "HRN-30102"), 380, 1.02, 0.019),
            new LineSetup("L06", "PRJ-CHARLIE", List.of("HRN-30110"), 390, 1.03, 0.012),
            // Crimping tools wear between maintenance stops (DEFECT_WEAR): good just after, poor just before
            new LineSetup("L07", "PRJ-DELTA", List.of("HRN-40500", "HRN-40501"), 470, 1.02, 0.005),
            new LineSetup("L08", "PRJ-DELTA", List.of("HRN-40510", "HRN-40512"), 450, 1.04, 0.011));

    private static final List<DefectType> DEFECT_TYPES = List.of(
            new DefectType("Mauvais sertissage", "Test électrique", 30),
            new DefectType("Fil inversé", "Test électrique", 15),
            new DefectType("Circuit ouvert", "Test électrique", 15),
            new DefectType("Connecteur endommagé", "Contrôle visuel", 12),
            new DefectType("Clip manquant", "Contrôle visuel", 13),
            new DefectType("Ruban mal posé", "Contrôle visuel", 8),
            new DefectType("Longueur hors tolérance", "Contrôle dimensionnel", 7));

    private static final int TOTAL_WEIGHT = DEFECT_TYPES.stream().mapToInt(DefectType::weight).sum();

    private final long seed;

    public SyntheticDataFactory(long seed) {
        this.seed = seed;
    }

    public SimulatedData generate(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("La date de fin est avant la date de début");
        }
        List<ProductionRecord> production = new ArrayList<>();
        List<DefectRecord> defects = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            if (day.getDayOfWeek() == DayOfWeek.SUNDAY) {
                continue;
            }
            Random rnd = new Random(seed * 1_000_003L + day.toEpochDay());
            for (Shift shift : Shift.values()) {
                for (LineSetup setup : LINES) {
                    ProductionRecord record = simulateShift(day, shift, setup, rnd);
                    production.add(record);
                    defects.addAll(splitDefects(record, rnd));
                }
            }
        }
        return new SimulatedData(List.copyOf(production), List.copyOf(defects));
    }

    private ProductionRecord simulateShift(LocalDate day, Shift shift, LineSetup setup, Random rnd) {
        String reference = setup.references().get(rnd.nextInt(setup.references().size()));
        int target = setup.baseTarget();

        boolean breakdown = rnd.nextDouble() < 0.03;
        int downtime = breakdown ? 60 + rnd.nextInt(121) : rnd.nextInt(31);

        double efficiency = setup.performance() + rnd.nextGaussian() * 0.03;
        if (shift == Shift.NUIT) {
            efficiency -= 0.03;
        }
        if (setup.line().equals(SPEED_WEAR.line())) {
            efficiency -= SPEED_WEAR.at(day);
        }
        efficiency = Math.clamp(efficiency, 0.75, 1.05);
        double availableRatio = (SHIFT_MINUTES - downtime) / (double) SHIFT_MINUTES;
        int produced = (int) Math.round(target * efficiency * availableRatio);

        boolean qualityIncident = rnd.nextDouble() < 0.02;
        double defectRate = qualityIncident
                ? 0.04 + rnd.nextDouble() * 0.02
                : Math.max(0, setup.defectRate() + rnd.nextGaussian() * 0.004
                              + (setup.line().equals(DEFECT_WEAR.line()) ? DEFECT_WEAR.at(day) : 0));
        int defects = (int) Math.round(produced * defectRate);

        return new ProductionRecord(day, shift, setup.line(), setup.project(), reference,
                target, produced, defects, downtime);
    }

    private List<DefectRecord> splitDefects(ProductionRecord record, Random rnd) {
        int[] counts = new int[DEFECT_TYPES.size()];
        // Defects due to worn crimping tools are crimping defects (first type)
        int wear = record.line().equals(DEFECT_WEAR.line())
                ? (int) Math.min(record.qtyDefects(), Math.round(record.qtyProduced() * DEFECT_WEAR.at(record.date())))
                : 0;
        counts[0] += wear;
        for (int i = wear; i < record.qtyDefects(); i++) {
            counts[pickDefectType(rnd)]++;
        }
        List<DefectRecord> result = new ArrayList<>();
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] > 0) {
                DefectType type = DEFECT_TYPES.get(i);
                result.add(new DefectRecord(record.date(), record.shift(), record.line(),
                        record.reference(), type.name(), type.station(), counts[i]));
            }
        }
        return result;
    }

    private static int pickDefectType(Random rnd) {
        int r = rnd.nextInt(TOTAL_WEIGHT);
        for (int i = 0; i < DEFECT_TYPES.size(); i++) {
            r -= DEFECT_TYPES.get(i).weight();
            if (r < 0) {
                return i;
            }
        }
        throw new IllegalStateException("unreachable");
    }
}
