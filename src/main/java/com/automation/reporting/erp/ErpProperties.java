package com.automation.reporting.erp;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Connection to the company ERP (read-only). Set by the company's IT team, normally through
 * environment variables; see docs/erp-integration.md.
 *
 * @param url                 JDBC URL, e.g. {@code jdbc:as400://host;naming=sql;libraries=REPORTING};
 *                            empty = no ERP connection
 * @param queryTimeoutSeconds a query running longer is cancelled
 * @param maxRows             safety limit on the rows read by one query
 * @param shiftCodes          ERP shift code → MATIN, APRES_MIDI or NUIT (labels like "Matin" also work)
 */
@ConfigurationProperties("app.erp")
public record ErpProperties(
        @DefaultValue("") String url,
        @DefaultValue("") String username,
        @DefaultValue("") String password,
        @DefaultValue("") String driverClassName,
        @DefaultValue("60") int queryTimeoutSeconds,
        @DefaultValue("500000") int maxRows,
        @DefaultValue Queries queries,
        Map<String, String> shiftCodes) {

    public boolean isConfigured() {
        return url != null && !url.isBlank();
    }

    /** The URL without credentials that some drivers accept in it. */
    public String safeUrl() {
        if (!isConfigured()) {
            return "";
        }
        return url.replaceAll("(?i)(password|pwd)=[^;&]*", "$1=****");
    }

    /**
     * SQL run on the ERP. Parameters: {@code :from} and {@code :to} (dates). Each query returns
     * the columns named in docs/erp-integration.md. {@code defects} empty = defect details come
     * from the imported Excel files.
     */
    public record Queries(
            @DefaultValue("""
                    SELECT PRODUCTION_DATE, SHIFT, LINE, PROJECT, REFERENCE,
                           QTY_TARGET, QTY_PRODUCED, QTY_DEFECTS, DOWNTIME_MIN
                    FROM REPORTING.V_PRODUCTION
                    WHERE PRODUCTION_DATE BETWEEN :from AND :to""") String production,
            @DefaultValue("") String defects,
            @DefaultValue("SELECT MAX(PRODUCTION_DATE) AS LATEST_DATE FROM REPORTING.V_PRODUCTION") String latestDate) {
    }
}
