package com.automation.reporting.data;

/** Production shift, with the label used in the Excel files. */
public enum Shift {
    MATIN("Matin"),
    APRES_MIDI("Après-midi"),
    NUIT("Nuit");

    private final String label;

    Shift(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Shift fromLabel(String text) {
        if (text != null) {
            for (Shift shift : values()) {
                if (shift.label.equalsIgnoreCase(text.trim())) {
                    return shift;
                }
            }
        }
        throw new IllegalArgumentException("Équipe inconnue : " + text);
    }
}
