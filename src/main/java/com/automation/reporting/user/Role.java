package com.automation.reporting.user;

/** The three actors of the system. */
public enum Role {
    /** Manages users, access rights and system settings. Sees every report. */
    ADMIN("Administrateur"),
    /** Imports Excel files, generates and downloads reports, sees statistics. */
    MANAGER("Responsable"),
    /** Only sees the reports they are allowed to. */
    EMPLOYE("Employé");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
