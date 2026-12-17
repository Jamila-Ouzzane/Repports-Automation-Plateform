package com.automation.reporting.kpi;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Targets used to flag results ({@code app.kpi} in application.yml).
 * The default values are assumptions, to be confirmed with the company.
 *
 * @param achievementTarget minimum produced / target, e.g. 0.95
 * @param qualityTarget     minimum (produced − defects) / produced, e.g. 0.985
 */
@ConfigurationProperties(prefix = "app.kpi")
public record KpiThresholds(
        @DefaultValue("0.95") double achievementTarget,
        @DefaultValue("0.985") double qualityTarget) {

    public boolean achievementOk(Figures f) {
        return f.achievementRate() == null || f.achievementRate() >= achievementTarget;
    }

    public boolean qualityOk(Figures f) {
        return f.qualityRate() == null || f.qualityRate() >= qualityTarget;
    }

    public boolean needsAttention(Figures f) {
        return !achievementOk(f) || !qualityOk(f);
    }
}
