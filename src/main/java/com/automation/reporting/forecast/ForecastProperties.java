package com.automation.reporting.forecast;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the forecasts ({@code app.forecast} in application.yml). See docs/previsions.md.
 *
 * @param enabled    false hides the forecasts everywhere
 * @param window     number of last working days of a line used to measure its trend
 * @param minHistory no forecast for a line with fewer days of data
 * @param horizon    number of working days forecast ahead
 */
@ConfigurationProperties(prefix = "app.forecast")
public record ForecastProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("15") int window,
        @DefaultValue("8") int minHistory,
        @DefaultValue("5") int horizon) {

    public static ForecastProperties defaults() {
        return new ForecastProperties(true, 15, 8, 5);
    }
}
