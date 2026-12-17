package com.automation.reporting.data;

import java.time.LocalDate;

/**
 * One line of production: what one line produced during one shift.
 * Every data source (Excel, mock, ERP) is converted to this type, so the
 * rest of the application never depends on where the data came from.
 */
public record ProductionRecord(
        LocalDate date,
        Shift shift,
        String line,
        String project,
        String reference,
        int qtyTarget,
        int qtyProduced,
        int qtyDefects,
        int downtimeMin) {
}
