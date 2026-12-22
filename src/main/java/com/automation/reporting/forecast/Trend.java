package com.automation.reporting.forecast;

import com.automation.reporting.anomaly.Metric;
import com.automation.reporting.web.Formats;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * A line whose indicator is getting worse, and where it is heading.
 *
 * @param current        today's level according to the trend (fraction)
 * @param forecast       level expected at the end of the horizon
 * @param perDay         change per working day (fraction, signed)
 * @param limit          target the indicator must respect: minimum achievement, or maximum defect rate
 * @param crossing       first forecast day beyond the limit, null if not within the horizon
 * @param history        the line's daily values used for the trend
 * @param projection     forecast values, one per future working day
 * @param cause          what the data shows, e.g. the defect type that increases
 * @param recommendation suggested preventive action
 */
public record Trend(
        String line,
        Metric metric,
        Status status,
        double current,
        double forecast,
        double perDay,
        double limit,
        LocalDate crossing,
        List<Point> history,
        List<Point> projection,
        String cause,
        String recommendation) {

    public record Point(LocalDate date, double value) {
    }

    public enum Status {
        /** Still within target today, beyond it within the horizon. */
        CIBLE_MENACEE("Cible menacée"),
        /** Getting worse, but either already beyond target or not beyond it within the horizon. */
        DEGRADATION("En dégradation");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE dd/MM", Locale.FRENCH);
    private static final Formats FMT = new Formats();

    public boolean threatened() {
        return status == Status.CIBLE_MENACEE;
    }

    public String currentText() {
        return metric.format(current);
    }

    public String forecastText() {
        return metric.format(forecast);
    }

    public String limitText() {
        return (metric.higherIsWorse() ? "max. " : "min. ") + metric.format(limit);
    }

    /** E.g. "+0,08 pt / jour". */
    public String perDayText() {
        String value = FMT.pct(Math.abs(perDay), 2).replace(" %", " pt");
        return (perDay < 0 ? "−" : "+") + value + " / jour";
    }

    /** E.g. "jeu. 03/12", or "—". */
    public String crossingText() {
        return crossing == null ? "—" : crossing.format(DAY);
    }
}
