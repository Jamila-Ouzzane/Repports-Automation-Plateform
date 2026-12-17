package com.automation.reporting.kpi;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.util.Locale;

/** Size of the periods used for trends ("évolution par période"). */
public enum Granularity {
    DAY("Jour"),
    WEEK("Semaine"),
    MONTH("Mois");

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter SHORT_DAY_FORMAT = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter SHORT_MONTH_FORMAT = DateTimeFormatter.ofPattern("MMM yy", Locale.FRENCH);

    private final String label;

    Granularity(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Days up to a month, weeks up to about four months, months beyond. */
    public static Granularity forRange(LocalDate from, LocalDate to) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days <= 31) {
            return DAY;
        }
        return days <= 120 ? WEEK : MONTH;
    }

    /** First day of the period containing {@code date}. Weeks start on Monday (ISO). */
    public LocalDate periodStart(LocalDate date) {
        return switch (this) {
            case DAY -> date;
            case WEEK -> date.with(DayOfWeek.MONDAY);
            case MONTH -> date.withDayOfMonth(1);
        };
    }

    /** E.g. "02/11/2026", "S45 2026", "novembre 2026". */
    public String periodLabel(LocalDate periodStart) {
        return switch (this) {
            case DAY -> periodStart.format(DAY_FORMAT);
            case WEEK -> "S" + periodStart.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
                    + " " + periodStart.get(IsoFields.WEEK_BASED_YEAR);
            case MONTH -> periodStart.format(MONTH_FORMAT);
        };
    }

    /** Shorter label for chart axes: "02/11", "S45", "nov. 26". */
    public String shortLabel(LocalDate periodStart) {
        return switch (this) {
            case DAY -> periodStart.format(SHORT_DAY_FORMAT);
            case WEEK -> "S" + periodStart.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
            case MONTH -> periodStart.format(SHORT_MONTH_FORMAT);
        };
    }
}
