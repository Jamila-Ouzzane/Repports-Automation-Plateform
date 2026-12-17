package com.automation.reporting.data;

import com.automation.reporting.generator.SyntheticDataFactory;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Simulated data. The same seed always gives the same values for a given day. */
@Component
@ConditionalOnProperty(name = "app.datasource.mode", havingValue = "mock")
public class MockDataSource implements ProductionDataSource {

    private final SyntheticDataFactory factory;

    public MockDataSource(@Value("${app.datasource.mock.seed:42}") long seed) {
        this.factory = new SyntheticDataFactory(seed);
    }

    @Override
    public List<ProductionRecord> fetchProduction(LocalDate from, LocalDate to) {
        return factory.generate(from, to).production();
    }

    @Override
    public List<DefectRecord> fetchDefects(LocalDate from, LocalDate to) {
        return factory.generate(from, to).defects();
    }

    /** Simulated data exists for every past day. */
    @Override
    public Optional<LocalDate> latestDate() {
        return Optional.of(LocalDate.now().minusDays(1));
    }
}
