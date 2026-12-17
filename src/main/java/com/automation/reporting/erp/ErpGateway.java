package com.automation.reporting.erp;

import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.data.Shift;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Read-only access to the ERP database. Only SELECT queries are run, on a connection opened in
 * read-only mode; the ERP account should also only have SELECT rights (see the integration guide).
 * The connection pool is created at first use, so the application starts even if the ERP is down.
 */
@Component
@EnableConfigurationProperties(ErpProperties.class)
public class ErpGateway {

    private static final Pattern SELECT_ONLY = Pattern.compile("(?is)^\\s*(SELECT|WITH)\\b[^;]*;?\\s*$");
    private static final Pattern FORBIDDEN = Pattern.compile(
            "(?i)\\b(INSERT|UPDATE|DELETE|MERGE|DROP|ALTER|CREATE|TRUNCATE|GRANT|REVOKE|CALL)\\b");

    private final ErpProperties properties;
    private final Map<String, Shift> shiftCodes;
    private volatile HikariDataSource dataSource;

    public ErpGateway(ErpProperties properties) {
        this.properties = properties;
        this.shiftCodes = parseShiftCodes(properties.shiftCodes());
        if (properties.isConfigured()) {
            checkReadOnly("production", properties.queries().production());
            checkReadOnly("latest-date", properties.queries().latestDate());
            if (hasDefectQuery()) {
                checkReadOnly("defects", properties.queries().defects());
            }
        }
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    public boolean hasDefectQuery() {
        return properties.queries().defects() != null && !properties.queries().defects().isBlank();
    }

    public ErpProperties properties() {
        return properties;
    }

    public List<ProductionRecord> fetchProduction(LocalDate from, LocalDate to) {
        return query("production", properties.queries().production(), from, to, (rs, row) -> {
            ErpValues v = new ErpValues(rs, row, shiftCodes);
            return new ProductionRecord(v.date("PRODUCTION_DATE"), v.shift("SHIFT"), v.text("LINE"),
                    v.text("PROJECT"), v.text("REFERENCE"), v.integer("QTY_TARGET"), v.integer("QTY_PRODUCED"),
                    v.integer("QTY_DEFECTS"), v.integer("DOWNTIME_MIN"));
        });
    }

    public List<DefectRecord> fetchDefects(LocalDate from, LocalDate to) {
        if (!hasDefectQuery()) {
            throw new IllegalStateException("No defect query configured");
        }
        return query("defects", properties.queries().defects(), from, to, (rs, row) -> {
            ErpValues v = new ErpValues(rs, row, shiftCodes);
            return new DefectRecord(v.date("INSPECTION_DATE"), v.shift("SHIFT"), v.text("LINE"),
                    v.text("REFERENCE"), v.text("DEFECT_TYPE"), v.text("STATION"), v.integer("DEFECT_COUNT"));
        });
    }

    public Optional<LocalDate> latestDate() {
        try {
            List<Object> values = jdbc().query(properties.queries().latestDate(), (rs, i) -> rs.getObject(1));
            if (values.isEmpty() || values.getFirst() == null) {
                return Optional.empty();
            }
            LocalDate date = ErpValues.toDate(values.getFirst());
            if (date == null) {
                throw new ErpDataException("Requête latest-date : date illisible « " + values.getFirst() + " »");
            }
            return Optional.of(date);
        } catch (DataAccessException e) {
            throw new ErpDataException("Lecture de l'ERP impossible (latest-date) : " + rootMessage(e), e);
        }
    }

    /** Connection check: returns the database product name and version. */
    public String ping() {
        try {
            return jdbc().execute((java.sql.Connection connection) -> {
                var meta = connection.getMetaData();
                return meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion();
            });
        } catch (DataAccessException e) {
            throw new ErpDataException("Connexion à l'ERP impossible : " + rootMessage(e), e);
        }
    }

    @FunctionalInterface
    private interface RowReader<T> {
        T read(ResultSet rs, int rowNumber) throws SQLException;
    }

    private <T> List<T> query(String name, String sql, LocalDate from, LocalDate to, RowReader<T> reader) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("from", java.sql.Date.valueOf(from))
                .addValue("to", java.sql.Date.valueOf(to));
        try {
            List<T> rows = new ArrayList<>();
            new NamedParameterJdbcTemplate(jdbc()).query(sql, params, rs -> {
                rows.add(reader.read(rs, rows.size() + 1));
            });
            if (rows.size() >= properties.maxRows()) {
                throw new ErpDataException("La requête " + name + " a renvoyé plus de " + properties.maxRows()
                        + " lignes : réduisez la période ou augmentez app.erp.max-rows");
            }
            return rows;
        } catch (DataAccessException e) {
            if (e.getCause() instanceof ErpDataException erp) {
                throw erp;
            }
            throw new ErpDataException("Lecture de l'ERP impossible (" + name + ") : " + rootMessage(e), e);
        }
    }

    private JdbcTemplate jdbc() {
        JdbcTemplate template = new JdbcTemplate(dataSource());
        template.setQueryTimeout(properties.queryTimeoutSeconds());
        template.setMaxRows(properties.maxRows());
        return template;
    }

    private DataSource dataSource() {
        if (!isConfigured()) {
            throw new ErpDataException("Connexion ERP non configurée (app.erp.url est vide)");
        }
        HikariDataSource ds = dataSource;
        if (ds == null) {
            synchronized (this) {
                ds = dataSource;
                if (ds == null) {
                    HikariConfig config = new HikariConfig();
                    config.setPoolName("erp");
                    config.setJdbcUrl(properties.url());
                    if (!properties.username().isBlank()) {
                        config.setUsername(properties.username());
                        config.setPassword(properties.password());
                    }
                    if (!properties.driverClassName().isBlank()) {
                        config.setDriverClassName(properties.driverClassName());
                    }
                    config.setReadOnly(true);
                    config.setAutoCommit(true);
                    config.setMaximumPoolSize(3);
                    config.setMinimumIdle(0);
                    config.setConnectionTimeout(15_000);
                    config.setIdleTimeout(120_000);
                    // Do not fail now if the ERP is unreachable: each query reports it
                    config.setInitializationFailTimeout(-1);
                    ds = new HikariDataSource(config);
                    dataSource = ds;
                }
            }
        }
        return ds;
    }

    @PreDestroy
    void close() {
        if (dataSource != null) {
            dataSource.close();
        }
    }

    static void checkReadOnly(String name, String sql) {
        String withoutLiterals = sql == null ? "" : sql.replaceAll("'[^']*'", "''");
        if (!SELECT_ONLY.matcher(withoutLiterals).matches() || FORBIDDEN.matcher(withoutLiterals).find()) {
            throw new IllegalStateException("app.erp.queries." + name
                    + " doit être une seule requête SELECT (lecture seule) : " + sql);
        }
    }

    private static Map<String, Shift> parseShiftCodes(Map<String, String> codes) {
        Map<String, Shift> map = new HashMap<>();
        if (codes != null) {
            codes.forEach((code, shift) -> {
                try {
                    map.put(code.strip().toUpperCase(Locale.ROOT), Shift.valueOf(shift.strip().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException e) {
                    throw new IllegalStateException("app.erp.shift-codes." + code + " : " + shift
                            + " n'est pas MATIN, APRES_MIDI ou NUIT");
                }
            });
        }
        return map;
    }

    static String rootMessage(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }
}
