package com.automation.reporting.importer;

public enum ImportFileType {
    PRODUCTION("Production"),
    DEFAUTS("Défauts");

    private final String label;

    ImportFileType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
