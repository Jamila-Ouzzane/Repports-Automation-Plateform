package com.automation.reporting.importer;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * A problem found in an imported file.
 *
 * @param excelRow   row number as shown in Excel (header = row 1), or null for a file-level problem
 * @param columnName column header as written in the file, or null
 * @param message    explanation for the user, in French
 */
@Embeddable
public record ImportIssue(
        @Column(name = "excel_row") Integer excelRow,
        @Column(name = "column_name", length = 100) String columnName,
        @Column(name = "message", nullable = false, length = 500) String message) {

    public static ImportIssue file(String message) {
        return new ImportIssue(null, null, message);
    }
}
