package com.automation.reporting.data;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Where production data comes from. The active implementation is chosen with
 * {@code app.datasource.mode}:
 * <ul>
 *   <li>{@code mock}: simulated data ({@link MockDataSource}), for development and demos;</li>
 *   <li>{@code excel}: data imported from uploaded Excel files ({@link ExcelDataSource});</li>
 *   <li>{@code erp}: read-only connection to the company ERP (DB2 IBM i), configured by the company's IT team (phase 8).</li>
 * </ul>
 * Both bounds are inclusive.
 */
public interface ProductionDataSource {

    List<ProductionRecord> fetchProduction(LocalDate from, LocalDate to);

    List<DefectRecord> fetchDefects(LocalDate from, LocalDate to);

    /** The most recent day with production data, if any. */
    Optional<LocalDate> latestDate();
}
