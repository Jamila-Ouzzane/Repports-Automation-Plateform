package com.automation.reporting.history;

/** How a stored report was produced. */
public enum ReportOrigin {
    MANUEL("Manuel"),
    PLANIFIE("Planifié");

    private final String label;

    ReportOrigin(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
