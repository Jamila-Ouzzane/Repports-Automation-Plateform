package com.automation.reporting.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class GranularityTest {

    private static final LocalDate START = LocalDate.of(2026, 1, 1);

    @Test
    void chosenFromThePeriodLength() {
        assertThat(Granularity.forRange(START, START)).isEqualTo(Granularity.DAY);
        assertThat(Granularity.forRange(START, START.plusDays(30))).isEqualTo(Granularity.DAY);   // 31 days
        assertThat(Granularity.forRange(START, START.plusDays(31))).isEqualTo(Granularity.WEEK);  // 32 days
        assertThat(Granularity.forRange(START, START.plusDays(119))).isEqualTo(Granularity.WEEK); // 120 days
        assertThat(Granularity.forRange(START, START.plusDays(120))).isEqualTo(Granularity.MONTH);
    }

    @Test
    void periodStart() {
        LocalDate thursday = LocalDate.of(2026, 11, 19);
        assertThat(Granularity.DAY.periodStart(thursday)).isEqualTo(thursday);
        assertThat(Granularity.WEEK.periodStart(thursday)).isEqualTo(LocalDate.of(2026, 11, 16));
        assertThat(Granularity.MONTH.periodStart(thursday)).isEqualTo(LocalDate.of(2026, 11, 1));
    }

    @Test
    void weekLabelUsesTheIsoWeekYear() {
        // Monday 28 December 2026 is in ISO week 53 of 2026
        assertThat(Granularity.WEEK.periodLabel(LocalDate.of(2026, 12, 28))).isEqualTo("S53 2026");
        // Monday 29 December 2025 is in ISO week 1 of 2026
        assertThat(Granularity.WEEK.periodLabel(LocalDate.of(2025, 12, 29))).isEqualTo("S1 2026");
    }
}
