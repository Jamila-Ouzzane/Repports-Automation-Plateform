package com.automation.reporting.data;

import java.time.LocalDate;

/**
 * Defects of one type found on one line during one shift.
 * For a given date/shift/line, the counts add up to {@link ProductionRecord#qtyDefects()}.
 */
public record DefectRecord(
        LocalDate date,
        Shift shift,
        String line,
        String reference,
        String defectType,
        String station,
        int count) {
}
