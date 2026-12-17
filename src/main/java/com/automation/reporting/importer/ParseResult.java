package com.automation.reporting.importer;

import java.util.List;

/**
 * Result of reading a file: the valid records and every error found.
 * The file is accepted only if {@code errors} is empty.
 *
 * @param emptyRows number of completely empty rows that were skipped
 */
public record ParseResult<T>(List<T> records, List<ImportIssue> errors, int emptyRows) {

    public static <T> ParseResult<T> rejected(List<ImportIssue> errors) {
        return new ParseResult<>(List.of(), errors, 0);
    }

    public boolean isValid() {
        return errors.isEmpty();
    }
}
