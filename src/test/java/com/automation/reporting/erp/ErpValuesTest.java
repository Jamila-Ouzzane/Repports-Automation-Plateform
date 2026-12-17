package com.automation.reporting.erp;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ErpValuesTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    @Test
    void readsTheUsualDateForms() {
        assertThat(ErpValues.toDate(Date.valueOf(DAY))).isEqualTo(DAY);
        assertThat(ErpValues.toDate(Timestamp.valueOf(DAY.atTime(6, 0)))).isEqualTo(DAY);
        assertThat(ErpValues.toDate("2026-12-01")).isEqualTo(DAY);
        assertThat(ErpValues.toDate(new BigDecimal("20261201"))).isEqualTo(DAY);
        assertThat(ErpValues.toDate(1261201)).isEqualTo(DAY);           // CYYMMDD
        assertThat(ErpValues.toDate("991231")).isEqualTo(LocalDate.of(1999, 12, 31)); // CYYMMDD, C = 0 dropped
        assertThat(ErpValues.toDate("20261201.0")).isEqualTo(DAY);
    }

    @Test
    void unreadableDatesGiveNull() {
        assertThat(ErpValues.toDate("20261341")).isNull();
        assertThat(ErpValues.toDate("hier")).isNull();
        assertThat(ErpValues.toDate("12")).isNull();
    }
}
