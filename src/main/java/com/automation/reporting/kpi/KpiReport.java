package com.automation.reporting.kpi;

import java.time.LocalDate;
import java.util.List;

/**
 * All indicators for one period. Used by the home page, the dashboard and the reports.
 *
 * @param thresholds        targets used to flag lines that need attention
 * @param defectDetailTotal sum of the defect file counts for the period; compare with
 *                          {@code total.defects()} to check the two files agree
 */
public record KpiReport(
        LocalDate from,
        LocalDate to,
        Granularity granularity,
        KpiThresholds thresholds,
        Figures total,
        List<Group> byLine,
        List<Group> byShift,
        List<Group> byProject,
        List<Period> trend,
        List<DefectShare> defectPareto,
        long defectDetailTotal) {

    /** Figures of one line, shift or project. */
    public record Group(String key, String label, Figures figures) {
    }

    /** Figures of one day, week or month. */
    public record Period(LocalDate start, String label, Figures figures) {
    }

    /**
     * One defect type, sorted from most to least frequent.
     *
     * @param share           fraction of all detailed defects
     * @param cumulativeShare running total of {@code share} (Pareto)
     */
    public record DefectShare(String defectType, String station, long count, double share, double cumulativeShare) {
    }

    public boolean hasData() {
        return !total.isEmpty();
    }

    /** Lines whose achievement or quality is below target. */
    public List<Group> linesNeedingAttention() {
        return byLine.stream().filter(g -> thresholds.needsAttention(g.figures())).toList();
    }

    /**
     * True when both files were imported for the period but their defect totals differ.
     * False when there is no defect detail at all (file not imported).
     */
    public boolean defectFilesDisagree() {
        return defectDetailTotal > 0 && defectDetailTotal != total.defects();
    }
}
