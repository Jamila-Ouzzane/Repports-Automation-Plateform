package com.automation.reporting.report;

import java.time.LocalDate;
import java.util.List;

/**
 * What a report contains, independent of its format. The PDF and Excel renderers
 * both draw from this, so the two versions of a report always show the same figures.
 */
public record ReportContent(
        ReportType type,
        String title,
        LocalDate from,
        LocalDate to,
        String periodLabel,
        String generatedLabel,
        List<Tile> tiles,
        List<Section> sections) {

    /** A headline indicator, e.g. "Taux de qualité · 98,63 % · Cible 98,5 %". */
    public record Tile(String label, String value, String note, boolean alert) {
    }

    /** A titled part of the report: an optional note, an optional chart and a table. */
    public record Section(String title, String note, Chart chart, Table table) {
    }

    /** How a column's values are formatted. Values are kept as numbers for Excel. */
    public enum CellKind {
        TEXT, INTEGER, SIGNED, PERCENT_1, PERCENT_2
    }

    public record Column(String header, CellKind kind) {
    }

    /** {@code alert} rows are highlighted (below target). */
    public record Row(List<Object> values, boolean alert) {
    }

    public record Table(List<Column> columns, List<Row> rows) {
    }

    public enum ChartKind {
        BAR, LINE
    }

    /**
     * @param percent values are fractions shown as percentages
     * @param target  optional horizontal target line (same unit as the values)
     */
    public record Chart(ChartKind kind, String valueAxis, List<String> categories, List<Series> series,
                        boolean percent, Double target) {
    }

    public record Series(String name, List<Number> values) {
    }

    /** The section with this title, if the report has one. */
    public java.util.Optional<Section> section(String title) {
        return sections.stream().filter(s -> s.title().equals(title)).findFirst();
    }
}
