package com.automation.reporting.report;

/** Kinds of reports. Users other than administrators only see the types they are allowed to. */
public enum ReportType {
    PRODUCTION("Rapport de production"),
    QUALITE("Rapport qualité");

    private final String label;

    ReportType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
