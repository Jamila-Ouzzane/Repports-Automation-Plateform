package com.automation.reporting.generator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.generator.SyntheticDataFactory.SimulatedData;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class SyntheticDataFactoryTest {

    private static final LocalDate FROM = LocalDate.of(2026, 11, 1);
    private static final LocalDate TO = LocalDate.of(2026, 11, 30);

    private final SyntheticDataFactory factory = new SyntheticDataFactory(42);

    @Test
    void sameSeedGivesSameData() {
        assertThat(new SyntheticDataFactory(42).generate(FROM, TO)).isEqualTo(factory.generate(FROM, TO));
    }

    @Test
    void aDayHasTheSameValuesWhateverTheRequestedRange() {
        LocalDate day = LocalDate.of(2026, 11, 18);
        List<ProductionRecord> alone = factory.generate(day, day).production();
        List<ProductionRecord> inMonth = factory.generate(FROM, TO).production().stream()
                .filter(r -> r.date().equals(day)).toList();
        assertThat(inMonth).isEqualTo(alone);
    }

    @Test
    void eightLinesThreeShiftsAndNoSundays() {
        List<ProductionRecord> production = factory.generate(FROM, TO).production();
        assertThat(production).noneMatch(r -> r.date().getDayOfWeek() == DayOfWeek.SUNDAY);
        // November 2026: 30 days, 5 Sundays -> 25 working days x 3 shifts x 8 lines
        assertThat(production).hasSize(25 * 3 * 8);
    }

    @Test
    void valuesAreRealistic() {
        for (ProductionRecord r : factory.generate(FROM, TO).production()) {
            assertThat(r.qtyProduced()).isBetween(0, (int) (r.qtyTarget() * 1.05) + 1);
            assertThat(r.qtyDefects()).isBetween(0, r.qtyProduced());
            assertThat(r.downtimeMin()).isBetween(0, SyntheticDataFactory.SHIFT_MINUTES);
        }
    }

    @Test
    void defectDetailsAddUpToProductionDefects() {
        SimulatedData data = factory.generate(FROM, TO);
        Map<String, Integer> fromDetails = data.defects().stream()
                .collect(Collectors.groupingBy(SyntheticDataFactoryTest::key,
                        Collectors.summingInt(DefectRecord::count)));
        for (ProductionRecord r : data.production()) {
            String key = r.date() + "|" + r.shift() + "|" + r.line();
            assertThat(fromDetails.getOrDefault(key, 0)).as(key).isEqualTo(r.qtyDefects());
        }
    }

    @Test
    void rejectsReversedRange() {
        assertThatThrownBy(() -> factory.generate(TO, FROM)).isInstanceOf(IllegalArgumentException.class);
    }

    private static String key(DefectRecord d) {
        return d.date() + "|" + d.shift() + "|" + d.line();
    }
}
