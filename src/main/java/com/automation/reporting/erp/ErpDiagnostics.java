package com.automation.reporting.erp;

import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.data.ProductionRecord;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;

/**
 * "Test the connection": connects to the ERP and runs each configured query on the last 7 days
 * with data, so the IT team can check the mapping before switching the application to the ERP.
 */
@Service
public class ErpDiagnostics {

    public static final int SAMPLE_ROWS = 5;

    private static final java.time.format.DateTimeFormatter DATE =
            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ErpGateway erp;

    public ErpDiagnostics(ErpGateway erp) {
        this.erp = erp;
    }

    /** One checked step. */
    public record Step(String name, boolean ok, String detail, long millis) {
    }

    public record Report(List<Step> steps, List<ProductionRecord> productionSample,
                         List<DefectRecord> defectSample) {

        public boolean ok() {
            return steps.stream().allMatch(Step::ok);
        }
    }

    public Report run() {
        List<Step> steps = new ArrayList<>();
        List<ProductionRecord> productionSample = List.of();
        List<DefectRecord> defectSample = List.of();

        Step connection = step("Connexion", () -> erp.ping());
        steps.add(connection);
        if (!connection.ok()) {
            return new Report(steps, productionSample, defectSample);
        }

        Optional<LocalDate>[] latest = new Optional[] {Optional.empty()};
        Step latestStep = step("Dernière date (requête latest-date)", () -> {
            latest[0] = erp.latestDate();
            return latest[0].map(DATE::format).orElse("aucune donnée");
        });
        steps.add(latestStep);
        if (!latestStep.ok() || latest[0].isEmpty()) {
            return new Report(steps, productionSample, defectSample);
        }

        LocalDate to = latest[0].get();
        LocalDate from = to.minusDays(6);
        List<ProductionRecord>[] production = new List[] {List.of()};
        String period = " du " + DATE.format(from) + " au " + DATE.format(to);
        steps.add(step("Production" + period, () -> {
            production[0] = erp.fetchProduction(from, to);
            int produced = production[0].stream().mapToInt(ProductionRecord::qtyProduced).sum();
            long lines = production[0].stream().map(ProductionRecord::line).distinct().count();
            return production[0].size() + " lignes lues · " + lines + " lignes de production · "
                    + produced + " pièces produites";
        }));
        productionSample = production[0].stream().limit(SAMPLE_ROWS).toList();

        if (erp.hasDefectQuery()) {
            List<DefectRecord>[] defects = new List[] {List.of()};
            steps.add(step("Défauts" + period, () -> {
                defects[0] = erp.fetchDefects(from, to);
                return defects[0].size() + " lignes lues · "
                        + defects[0].stream().mapToInt(DefectRecord::count).sum() + " défauts";
            }));
            defectSample = defects[0].stream().limit(SAMPLE_ROWS).toList();
        } else {
            steps.add(new Step("Défauts", true,
                    "pas de requête ERP : le détail des défauts vient des fichiers Excel importés", 0));
        }
        return new Report(steps, productionSample, defectSample);
    }

    private static Step step(String name, Supplier<String> action) {
        long start = System.nanoTime();
        try {
            String detail = action.get();
            return new Step(name, true, detail, (System.nanoTime() - start) / 1_000_000);
        } catch (RuntimeException e) {
            String message = e instanceof ErpDataException ? e.getMessage() : ErpGateway.rootMessage(e);
            return new Step(name, false, message, (System.nanoTime() - start) / 1_000_000);
        }
    }
}
