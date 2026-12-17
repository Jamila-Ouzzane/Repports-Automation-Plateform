package com.automation.reporting.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class FrequencyTest {

    private static final LocalTime EIGHT = LocalTime.of(8, 0);
    /** Wednesday. */
    private static final LocalDate WED = LocalDate.of(2026, 12, 16);

    @Test
    void dailyCoversTheDayBefore() {
        assertThat(Frequency.DAILY.period(WED)).containsExactly(WED.minusDays(1), WED.minusDays(1));
    }

    @Test
    void weeklyCoversThePreviousMondayToSunday() {
        assertThat(Frequency.WEEKLY.period(WED))
                .containsExactly(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 13));
        // Sent on a Monday: the week that just ended
        assertThat(Frequency.WEEKLY.period(LocalDate.of(2026, 12, 14)))
                .containsExactly(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 13));
    }

    @Test
    void monthlyCoversThePreviousMonth() {
        assertThat(Frequency.MONTHLY.period(LocalDate.of(2026, 12, 1)))
                .containsExactly(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        assertThat(Frequency.MONTHLY.period(LocalDate.of(2027, 3, 5)))
                .containsExactly(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28));
    }

    @Test
    void nextSendings() {
        LocalDateTime wedNoon = WED.atTime(12, 0);
        assertThat(Frequency.DAILY.cron(EIGHT, null, null).next(wedNoon)).isEqualTo(WED.plusDays(1).atTime(8, 0));
        assertThat(Frequency.DAILY.cron(EIGHT, null, null).next(WED.atTime(7, 59))).isEqualTo(WED.atTime(8, 0));
        assertThat(Frequency.WEEKLY.cron(LocalTime.of(7, 30), DayOfWeek.MONDAY, null).next(wedNoon))
                .isEqualTo(LocalDate.of(2026, 12, 21).atTime(7, 30));
        assertThat(Frequency.MONTHLY.cron(EIGHT, null, 1).next(wedNoon))
                .isEqualTo(LocalDate.of(2027, 1, 1).atTime(8, 0));
    }

    @Test
    void descriptions() {
        assertThat(Frequency.DAILY.describe(EIGHT, null, null)).isEqualTo("Tous les jours à 08:00");
        assertThat(Frequency.WEEKLY.describe(LocalTime.of(7, 30), DayOfWeek.MONDAY, null))
                .isEqualTo("Chaque lundi à 07:30");
        assertThat(Frequency.MONTHLY.describe(EIGHT, null, 1)).isEqualTo("Le 1er de chaque mois à 08:00");
        assertThat(Frequency.MONTHLY.describe(EIGHT, null, 15)).isEqualTo("Le 15 de chaque mois à 08:00");
    }
}
