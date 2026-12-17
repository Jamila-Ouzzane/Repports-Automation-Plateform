package com.automation.reporting.importer;

public enum ImportStatus {
    /** The file is being checked. */
    EN_COURS("En cours"),
    /** All rows are valid; the data was saved. */
    VALIDE("Validé"),
    /** The file has errors; nothing was saved. */
    REJETE("Rejeté");

    private final String label;

    ImportStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
