package com.automation.reporting.kpi;

import com.automation.reporting.data.ProductionRecord;
import java.util.Collection;

/**
 * Production totals for a group of rows (a line, a shift, a day…) and the
 * indicators derived from them. See docs/kpi.md for the formulas.
 *
 * <p>Rates are fractions (0.985 = 98.5 %). A rate is {@code null} when it
 * cannot be computed (division by zero), never a misleading 0.
 *
 * @param shifts number of rows, i.e. line × shift worked
 */
public record Figures(long produced, long target, long defects, long downtimeMin, int shifts) {

    /** Planned time of one shift, in minutes. */
    public static final int SHIFT_MINUTES = 480;

    public static final Figures EMPTY = new Figures(0, 0, 0, 0, 0);

    public static Figures of(Collection<ProductionRecord> records) {
        long produced = 0;
        long target = 0;
        long defects = 0;
        long downtime = 0;
        for (ProductionRecord r : records) {
            produced += r.qtyProduced();
            target += r.qtyTarget();
            defects += r.qtyDefects();
            downtime += r.downtimeMin();
        }
        return new Figures(produced, target, defects, downtime, records.size());
    }

    public boolean isEmpty() {
        return shifts == 0;
    }

    /** Produced minus target (negative = behind target). */
    public long gap() {
        return produced - target;
    }

    /** Taux de réalisation = produced / target. */
    public Double achievementRate() {
        return ratio(produced, target);
    }

    /** Taux de défaut = defects / produced. */
    public Double defectRate() {
        return ratio(defects, produced);
    }

    /** Taux de qualité = (produced − defects) / produced. */
    public Double qualityRate() {
        Double defectRate = defectRate();
        return defectRate == null ? null : 1 - defectRate;
    }

    /** Defects per million parts produced. */
    public Double ppm() {
        Double defectRate = defectRate();
        return defectRate == null ? null : defectRate * 1_000_000;
    }

    /** Disponibilité = 1 − downtime / planned time (shifts × 480 min). */
    public Double availabilityRate() {
        Double downtimeRate = ratio(downtimeMin, (long) shifts * SHIFT_MINUTES);
        return downtimeRate == null ? null : 1 - downtimeRate;
    }

    private static Double ratio(long numerator, long denominator) {
        return denominator == 0 ? null : (double) numerator / denominator;
    }
}
