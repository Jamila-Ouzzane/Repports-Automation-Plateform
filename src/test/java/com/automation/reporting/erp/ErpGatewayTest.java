package com.automation.reporting.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.data.Shift;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ErpGatewayTest {

    static final String DEFECTS = "SELECT * FROM REPORTING.V_DEFECTS WHERE INSPECTION_DATE BETWEEN :from AND :to";
    static final Map<String, String> SHIFTS = Map.of("1", "MATIN", "2", "APRES_MIDI", "3", "NUIT");

    private static final LocalDate DEC_1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate DEC_2 = LocalDate.of(2026, 12, 2);

    private ErpGateway gateway;

    @AfterEach
    void close() {
        if (gateway != null) {
            gateway.close();
        }
    }

    /** A fresh fake ERP database for each gateway. */
    static String fakeErpUrl() {
        return "jdbc:h2:mem:erp-" + UUID.randomUUID() + ";MODE=DB2;DB_CLOSE_DELAY=-1;"
                + "INIT=RUNSCRIPT FROM 'classpath:erp/fake-erp.sql'";
    }

    private ErpGateway gateway(String production, String defects) {
        ErpProperties defaults = defaults();
        gateway = new ErpGateway(new ErpProperties(fakeErpUrl(), "", "", "", 10, 1000,
                new ErpProperties.Queries(production == null ? defaults.queries().production() : production,
                        defects, defaults.queries().latestDate()), SHIFTS));
        return gateway;
    }

    private static ErpProperties defaults() {
        // Default queries, as bound from an empty configuration
        return new org.springframework.boot.context.properties.bind.Binder(
                new org.springframework.boot.context.properties.source.MapConfigurationPropertySource(
                        Map.of("app.erp.url", "x")))
                .bind("app.erp", ErpProperties.class).get();
    }

    @Test
    void readsProductionThroughTheDefaultView() {
        List<ProductionRecord> rows = gateway(null, "").fetchProduction(DEC_1, DEC_1);

        assertThat(rows).hasSize(3);
        assertThat(rows.getFirst()).isEqualTo(
                new ProductionRecord(DEC_1, Shift.MATIN, "L01", "PRJ-A", "REF-1", 100, 98, 2, 10));
        assertThat(rows).extracting(ProductionRecord::shift).contains(Shift.APRES_MIDI);
        assertThat(gateway.fetchProduction(DEC_1, DEC_2)).hasSize(4);
        assertThat(gateway.latestDate()).contains(DEC_2);
        assertThat(gateway.ping()).startsWith("H2");
    }

    @Test
    void readsDefectsWhenAQueryIsSet() {
        List<DefectRecord> rows = gateway(null, DEFECTS).fetchDefects(DEC_1, DEC_2);

        assertThat(rows).hasSize(4);
        assertThat(rows.getFirst()).isEqualTo(
                new DefectRecord(DEC_1, Shift.MATIN, "L01", "REF-1", "Fil inversé", "P1", 2));
        assertThat(gateway.hasDefectQuery()).isTrue();
        assertThat(gateway(null, "").hasDefectQuery()).isFalse();
    }

    @Test
    void readsNumericIbmDates() {
        String query = """
                SELECT PRDDAT_NUM AS PRODUCTION_DATE, SHIFT_CODE AS SHIFT, LINE_ID AS LINE, PROJECT,
                       PART_NO AS REFERENCE, QTY_PLAN AS QTY_TARGET, QTY_OUT AS QTY_PRODUCED,
                       QTY_SCRAP AS QTY_DEFECTS, STOP_MIN AS DOWNTIME_MIN
                FROM REPORTING.PRODUCTION_LOG WHERE PRDDAT BETWEEN :from AND :to""";

        assertThat(gateway(query, "").fetchProduction(DEC_2, DEC_2))
                .extracting(ProductionRecord::date).containsExactly(DEC_2);
    }

    @Test
    void unknownShiftCodeNamesTheRowAndColumn() {
        String query = defaults().queries().production().replace("SHIFT,", "'X' AS SHIFT,");

        assertThatThrownBy(() -> gateway(query, "").fetchProduction(DEC_1, DEC_1))
                .isInstanceOf(ErpDataException.class)
                .hasMessageContaining("Ligne 1").hasMessageContaining("SHIFT").hasMessageContaining("« X »");
    }

    @Test
    void missingColumnIsExplained() {
        String query = defaults().queries().production().replace("DOWNTIME_MIN", "DOWNTIME_MIN AS STOPS");

        assertThatThrownBy(() -> gateway(query, "").fetchProduction(DEC_1, DEC_1))
                .isInstanceOf(ErpDataException.class).hasMessageContaining("Colonne DOWNTIME_MIN absente");
    }

    @Test
    void sqlErrorsAreReported() {
        assertThatThrownBy(() -> gateway("SELECT * FROM REPORTING.NOPE WHERE 1 = 1 OR :from = :to", "")
                .fetchProduction(DEC_1, DEC_1))
                .isInstanceOf(ErpDataException.class).hasMessageContaining("Lecture de l'ERP impossible (production)");
    }

    @Test
    void onlySelectQueriesAreAccepted() {
        assertThatThrownBy(() -> gateway("DELETE FROM REPORTING.PRODUCTION_LOG", ""))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("SELECT");
        assertThatThrownBy(() -> gateway("SELECT 1 FROM SYSIBM.SYSDUMMY1; DROP TABLE REPORTING.PRODUCTION_LOG", ""))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> gateway(null, "UPDATE REPORTING.DEFECT_LOG SET NB = 0"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("defects");
        // A forbidden word inside a text literal is fine
        ErpGateway.checkReadOnly("production", "SELECT * FROM T WHERE COMMENT <> 'DELETE'");
        ErpGateway.checkReadOnly("production", "WITH X AS (SELECT 1 AS A FROM T) SELECT * FROM X");
    }

    @Test
    void notConfiguredSaysSo() {
        ErpProperties empty = new ErpProperties("", "", "", "", 10, 10, defaults().queries(), Map.of());
        gateway = new ErpGateway(empty);
        assertThat(gateway.isConfigured()).isFalse();
        assertThatThrownBy(gateway::ping).hasMessageContaining("non configurée");
    }

    @Test
    void passwordIsHiddenInTheUrl() {
        ErpProperties props = new ErpProperties("jdbc:as400://srv;user=LECT;password=secret;naming=sql", "", "", "",
                10, 10, defaults().queries(), Map.of());
        assertThat(props.safeUrl()).isEqualTo("jdbc:as400://srv;user=LECT;password=****;naming=sql");
    }
}
