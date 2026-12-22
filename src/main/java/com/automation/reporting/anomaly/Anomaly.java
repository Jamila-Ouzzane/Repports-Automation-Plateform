package com.automation.reporting.anomaly;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * One unusual day of one production line.
 *
 * @param value          the day's value (fraction or minutes, see {@link Metric})
 * @param usual          the line's normal value: median of its previous days
 * @param score          distance from normal, in typical spreads (always positive = worse)
 * @param shift          the shift that contributed most, e.g. "Nuit"
 * @param cause          what the data shows about the cause, e.g. the main defect type
 * @param recommendation suggested next step
 */
public record Anomaly(
        LocalDate date,
        String line,
        Metric metric,
        Severity severity,
        double value,
        double usual,
        double score,
        String shift,
        String cause,
        String recommendation) {

    public enum Severity {
        CRITIQUE("Critique"), ATTENTION("À surveiller");

        private final String label;

        Severity(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE dd/MM", Locale.FRENCH);

    /** E.g. "lun. 23/11". */
    public String dayLabel() {
        return date.format(DAY);
    }

    public String valueText() {
        return metric.format(value);
    }

    public String usualText() {
        return metric.format(usual);
    }

    public boolean critical() {
        return severity == Severity.CRITIQUE;
    }
}
