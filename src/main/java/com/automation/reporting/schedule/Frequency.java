package com.automation.reporting.schedule;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import org.springframework.scheduling.support.CronExpression;

/**
 * How often a report is sent, and which period it covers: the day, week or month that
 * ended before the sending day.
 */
public enum Frequency {
    DAILY("Quotidien"),
    WEEKLY("Hebdomadaire"),
    MONTHLY("Mensuel");

    private final String label;

    Frequency(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Covered period for a sending on {@code runDate}: [from, to]. */
    public LocalDate[] period(LocalDate runDate) {
        return switch (this) {
            case DAILY -> new LocalDate[] {runDate.minusDays(1), runDate.minusDays(1)};
            case WEEKLY -> {
                LocalDate monday = runDate.minusWeeks(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                yield new LocalDate[] {monday, monday.plusDays(6)};
            }
            case MONTHLY -> {
                LocalDate first = runDate.minusMonths(1).withDayOfMonth(1);
                yield new LocalDate[] {first, first.with(TemporalAdjusters.lastDayOfMonth())};
            }
        };
    }

    /** Spring cron expression (second minute hour day month weekday). */
    public CronExpression cron(LocalTime time, DayOfWeek dayOfWeek, Integer dayOfMonth) {
        String minuteHour = time.getMinute() + " " + time.getHour();
        String expression = switch (this) {
            case DAILY -> "0 " + minuteHour + " * * *";
            case WEEKLY -> "0 " + minuteHour + " * * " + dayOfWeek.name().substring(0, 3);
            case MONTHLY -> "0 " + minuteHour + " " + dayOfMonth + " * *";
        };
        return CronExpression.parse(expression);
    }

    /** E.g. "Tous les jours à 08:00", "Chaque lundi à 07:30", "Le 1er de chaque mois à 08:00". */
    public String describe(LocalTime time, DayOfWeek dayOfWeek, Integer dayOfMonth) {
        String at = " à " + String.format("%02d:%02d", time.getHour(), time.getMinute());
        return switch (this) {
            case DAILY -> "Tous les jours" + at;
            case WEEKLY -> "Chaque " + dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRANCE) + at;
            case MONTHLY -> "Le " + (dayOfMonth == 1 ? "1er" : dayOfMonth) + " de chaque mois" + at;
        };
    }

    /** E.g. "la veille", "la semaine précédente (lundi → dimanche)". */
    public String periodDescription() {
        return switch (this) {
            case DAILY -> "la veille";
            case WEEKLY -> "la semaine précédente (lundi → dimanche)";
            case MONTHLY -> "le mois précédent";
        };
    }
}
