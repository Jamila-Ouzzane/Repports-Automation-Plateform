package com.automation.reporting.anomaly;

import com.automation.reporting.kpi.Figures;
import com.automation.reporting.web.Formats;

/**
 * Indicators watched by the anomaly detection, each in its "bad" direction only
 * (a day far better than usual is not an anomaly).
 *
 * <p>{@code minDeviation} is the smallest difference from normal that is worth reporting, and
 * {@code minSpread} the smallest typical spread assumed, so that a very stable line does not raise
 * alerts for tiny changes. Both are in the unit of the value (fraction or minutes).
 */
public enum Metric {

    ACHIEVEMENT("Réalisation / objectif", Family.PRODUCTION, false, 0.03, 0.015),
    DOWNTIME("Temps d’arrêt", Family.PRODUCTION, true, 45, 15),
    DEFECT_RATE("Taux de défaut", Family.QUALITY, true, 0.004, 0.002);

    /** Which report type, and so which permission, the metric belongs to. */
    public enum Family {
        PRODUCTION, QUALITY
    }

    private static final Formats FMT = new Formats();

    private final String label;
    private final Family family;
    private final boolean higherIsWorse;
    private final double minDeviation;
    private final double minSpread;

    Metric(String label, Family family, boolean higherIsWorse, double minDeviation, double minSpread) {
        this.label = label;
        this.family = family;
        this.higherIsWorse = higherIsWorse;
        this.minDeviation = minDeviation;
        this.minSpread = minSpread;
    }

    public String label() {
        return label;
    }

    public Family family() {
        return family;
    }

    public boolean higherIsWorse() {
        return higherIsWorse;
    }

    double minDeviation() {
        return minDeviation;
    }

    double minSpread() {
        return minSpread;
    }

    /** The value for a group of rows, or null when it cannot be computed. */
    public Double value(Figures f) {
        return switch (this) {
            case ACHIEVEMENT -> f.achievementRate();
            case DOWNTIME -> (double) f.downtimeMin();
            case DEFECT_RATE -> f.defectRate();
        };
    }

    public String format(double value) {
        return switch (this) {
            case ACHIEVEMENT -> FMT.pct(value, 1);
            case DOWNTIME -> FMT.num(Math.round(value)) + " min";
            case DEFECT_RATE -> FMT.pct(value, 2);
        };
    }
}
