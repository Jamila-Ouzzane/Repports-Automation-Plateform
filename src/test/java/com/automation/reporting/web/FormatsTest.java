package com.automation.reporting.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FormatsTest {

    private final Formats fmt = new Formats();

    @Test
    void percentages() {
        assertThat(fmt.pct(0.98734, 2)).isEqualTo("98,73 %");
        assertThat(fmt.pct(0.95, 1)).isEqualTo("95,0 %");
        assertThat(fmt.pct(null, 1)).isEqualTo("—");
    }

    @Test
    void numbers() {
        assertThat(fmt.num(55598)).isEqualTo("55 598");
        assertThat(fmt.num(8670.6)).isEqualTo("8 671");
        assertThat(fmt.num(null)).isEqualTo("—");
        assertThat(fmt.signed(-1234)).isEqualTo("−1 234");
        assertThat(fmt.signed(35)).isEqualTo("+35");
        assertThat(fmt.signed(0)).isEqualTo("0");
    }

    @Test
    void sizes() {
        assertThat(fmt.size(812)).isEqualTo("812 o");
        assertThat(fmt.size(245_760)).isEqualTo("240 Ko");
        assertThat(fmt.size(3_250_000)).isEqualTo("3,1 Mo");
    }
}
