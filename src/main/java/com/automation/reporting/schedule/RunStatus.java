package com.automation.reporting.schedule;

/** Result of the last sending of a schedule. */
public enum RunStatus {
    ENVOYE("Envoyé"),
    AUCUNE_DONNEE("Aucune donnée"),
    ECHEC("Échec");

    private final String label;

    RunStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
