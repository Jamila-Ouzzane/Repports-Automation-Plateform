package com.automation.reporting.anomaly;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the anomaly detection ({@code app.anomaly} in application.yml). See docs/anomalies.md.
 *
 * @param enabled        false hides the anomalies everywhere
 * @param window         number of previous working days of the same line used as its "normal"
 * @param minHistory     a day is only checked when at least this many previous days exist
 * @param attentionScore distance from normal, in typical spreads, from which a day is flagged
 * @param criticalScore  distance from which it is flagged as critical
 */
@ConfigurationProperties(prefix = "app.anomaly")
public record AnomalyProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("20") int window,
        @DefaultValue("7") int minHistory,
        @DefaultValue("3.5") double attentionScore,
        @DefaultValue("6") double criticalScore) {

    public static AnomalyProperties defaults() {
        return new AnomalyProperties(true, 20, 7, 3.5, 6);
    }
}
