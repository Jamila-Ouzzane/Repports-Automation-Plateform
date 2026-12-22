package com.automation.reporting.report;

import com.automation.reporting.anomaly.Anomaly;
import com.automation.reporting.anomaly.AnomalyService;
import com.automation.reporting.forecast.ForecastService;
import com.automation.reporting.forecast.Trend;
import com.automation.reporting.kpi.Figures;
import com.automation.reporting.kpi.KpiReport;
import com.automation.reporting.kpi.KpiReport.DefectShare;
import com.automation.reporting.kpi.KpiReport.Group;
import com.automation.reporting.kpi.KpiThresholds;
import com.automation.reporting.report.ReportContent.CellKind;
import com.automation.reporting.report.ReportContent.Chart;
import com.automation.reporting.report.ReportContent.ChartKind;
import com.automation.reporting.report.ReportContent.Column;
import com.automation.reporting.report.ReportContent.Row;
import com.automation.reporting.report.ReportContent.Section;
import com.automation.reporting.report.ReportContent.Series;
import com.automation.reporting.report.ReportContent.Table;
import com.automation.reporting.report.ReportContent.Tile;
import com.automation.reporting.web.Formats;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Decides what goes into each type of report. */
@Component
public class ReportContentBuilder {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Title of the anomalies section, also used by the email. */
    public static final String ANOMALY_SECTION = "Anomalies détectées";
    /** Title of the forecasts section, also used by the email. */
    public static final String FORECAST_SECTION = "Prévisions";
    /** Anomalies whose recommendation is written in the report. */
    static final int MAX_RECOMMENDATIONS = 5;

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");

    private final Formats fmt;

    public ReportContentBuilder(Formats fmt) {
        this.fmt = fmt;
    }

    public ReportContent build(ReportType type, KpiReport kpi, String generatedBy, LocalDateTime generatedAt) {
        return build(type, kpi, List.of(), null, generatedBy, generatedAt);
    }

    /**
     * @param anomalies anomalies of the period, all families: only those of this report type are kept
     * @param forecasts forecasts from the end of the period, all families; null when the period does not end
     *                  on the last day with data (no forecast section then)
     */
    public ReportContent build(ReportType type, KpiReport kpi, List<Anomaly> anomalies, List<Trend> forecasts,
                               String generatedBy, LocalDateTime generatedAt) {
        String period = kpi.from().equals(kpi.to())
                ? "Journée du " + kpi.from().format(DATE)
                : "Période du " + kpi.from().format(DATE) + " au " + kpi.to().format(DATE);
        String generated = "Généré le " + generatedAt.format(DATE_TIME) + " par " + generatedBy;
        String title = type.label() + (kpi.from().equals(kpi.to()) ? " - " + kpi.from().format(DATE) : "");

        return switch (type) {
            case PRODUCTION -> new ReportContent(type, title, kpi.from(), kpi.to(), period, generated,
                    productionTiles(kpi), withAnalysis(productionSections(kpi),
                            AnomalyService.visible(anomalies, true, false),
                            forecasts == null ? null : ForecastService.visible(forecasts, true, false)));
            case QUALITE -> new ReportContent(type, title, kpi.from(), kpi.to(), period, generated,
                    qualityTiles(kpi), withAnalysis(qualitySections(kpi),
                            AnomalyService.visible(anomalies, false, true),
                            forecasts == null ? null : ForecastService.visible(forecasts, false, true)));
        };
    }

    // ---------------------------------------------------------------- production

    private List<Tile> productionTiles(KpiReport kpi) {
        Figures t = kpi.total();
        KpiThresholds goal = kpi.thresholds();
        return List.of(
                new Tile("Production", fmt.num(t.produced()), "unités", false),
                new Tile("Objectif", fmt.num(t.target()), "unités", false),
                new Tile("Réalisation / objectif", fmt.pct(t.achievementRate(), 1),
                        "Cible " + fmt.pct(goal.achievementTarget(), 1), !goal.achievementOk(t)),
                new Tile("Écart", fmt.signed(t.gap()), "unités", t.gap() < 0),
                new Tile("Disponibilité", fmt.pct(t.availabilityRate(), 1),
                        fmt.num(t.downtimeMin()) + " min d’arrêt", false),
                new Tile("Taux de qualité", fmt.pct(t.qualityRate(), 2),
                        "Cible " + fmt.pct(goal.qualityTarget(), 1), !goal.qualityOk(t)));
    }

    private List<Section> productionSections(KpiReport kpi) {
        KpiThresholds goal = kpi.thresholds();
        List<Section> sections = new ArrayList<>();

        sections.add(new Section("Production par ligne",
                belowTargetNote(kpi, "l'objectif de réalisation", goal.achievementTarget(), f -> !goal.achievementOk(f)),
                new Chart(ChartKind.BAR, "Unités", labels(kpi.byLine()),
                        List.of(new Series("Production", values(kpi.byLine(), Figures::produced)),
                                new Series("Objectif", values(kpi.byLine(), Figures::target))),
                        false, null),
                productionTable("Ligne", kpi.byLine(), goal)));

        if (kpi.trend().size() > 1) {
            sections.add(new Section("Évolution par " + kpi.granularity().label().toLowerCase(), null,
                    new Chart(ChartKind.LINE, "Unités", chartPeriods(kpi),
                            List.of(new Series("Production", periodValues(kpi, Figures::produced)),
                                    new Series("Objectif", periodValues(kpi, Figures::target))),
                            false, null),
                    productionTable(kpi.granularity().label(), periodGroups(kpi), goal)));
        }

        sections.add(new Section("Production par équipe", null, null, productionTable("Équipe", kpi.byShift(), goal)));
        sections.add(new Section("Production par projet", null, null, productionTable("Projet", kpi.byProject(), goal)));
        return sections;
    }

    private Table productionTable(String firstColumn, List<Group> groups, KpiThresholds goal) {
        List<Column> columns = List.of(
                new Column(firstColumn, CellKind.TEXT),
                new Column("Production", CellKind.INTEGER),
                new Column("Objectif", CellKind.INTEGER),
                new Column("Réalisation", CellKind.PERCENT_1),
                new Column("Écart", CellKind.SIGNED),
                new Column("Disponibilité", CellKind.PERCENT_1));
        List<Row> rows = groups.stream().map(g -> {
            Figures f = g.figures();
            return new Row(Arrays.asList(g.label(), f.produced(), f.target(), f.achievementRate(), f.gap(),
                    f.availabilityRate()), !goal.achievementOk(f));
        }).collect(Collectors.toCollection(ArrayList::new));
        return new Table(columns, rows);
    }

    // ---------------------------------------------------------------- quality

    private List<Tile> qualityTiles(KpiReport kpi) {
        Figures t = kpi.total();
        KpiThresholds goal = kpi.thresholds();
        String topDefect = kpi.defectPareto().isEmpty() ? "—" : kpi.defectPareto().getFirst().defectType();
        String topShare = kpi.defectPareto().isEmpty() ? "fichier des défauts non importé"
                : fmt.pct(kpi.defectPareto().getFirst().share(), 0) + " des défauts";
        return List.of(
                new Tile("Taux de qualité", fmt.pct(t.qualityRate(), 2),
                        "Cible " + fmt.pct(goal.qualityTarget(), 1), !goal.qualityOk(t)),
                new Tile("Défauts", fmt.num(t.defects()), "pièces", false),
                new Tile("PPM", fmt.num(t.ppm()), "défauts par million", false),
                new Tile("Production", fmt.num(t.produced()), "unités contrôlées", false),
                new Tile("Taux de défaut", fmt.pct(t.defectRate(), 2), "défauts / production", false),
                new Tile("Défaut principal", topDefect, topShare, false));
    }

    private List<Section> qualitySections(KpiReport kpi) {
        KpiThresholds goal = kpi.thresholds();
        List<Section> sections = new ArrayList<>();

        if (!kpi.defectPareto().isEmpty()) {
            List<DefectShare> pareto = kpi.defectPareto();
            String note = kpi.defectFilesDisagree()
                    ? "Attention : le fichier des défauts totalise " + fmt.num(kpi.defectDetailTotal())
                      + " défauts, le fichier de production " + fmt.num(kpi.total().defects()) + "."
                    : null;
            List<Row> rows = pareto.stream().map(d -> new Row(
                    Arrays.asList(d.defectType(), d.station(), d.count(), d.share(), d.cumulativeShare()), false))
                    .collect(Collectors.toCollection(ArrayList::new));
            sections.add(new Section("Défauts par type (Pareto)", note,
                    new Chart(ChartKind.BAR, "Défauts", pareto.stream().map(DefectShare::defectType).toList(),
                            List.of(new Series("Défauts", pareto.stream().map(d -> (Number) d.count()).toList())),
                            false, null),
                    new Table(List.of(
                            new Column("Type de défaut", CellKind.TEXT),
                            new Column("Poste", CellKind.TEXT),
                            new Column("Nombre", CellKind.INTEGER),
                            new Column("Part", CellKind.PERCENT_1),
                            new Column("Cumul", CellKind.PERCENT_1)), rows)));
        } else {
            sections.add(new Section("Défauts par type", "Le fichier des défauts n'a pas été importé pour cette période.",
                    null, null));
        }

        sections.add(new Section("Qualité par ligne",
                belowTargetNote(kpi, "la cible de qualité", goal.qualityTarget(), f -> !goal.qualityOk(f)),
                new Chart(ChartKind.BAR, "Taux de qualité", labels(kpi.byLine()),
                        List.of(new Series("Taux de qualité", values(kpi.byLine(), Figures::qualityRate))),
                        true, goal.qualityTarget()),
                qualityTable("Ligne", kpi.byLine(), goal)));

        if (kpi.trend().size() > 1) {
            sections.add(new Section("Évolution par " + kpi.granularity().label().toLowerCase(), null,
                    new Chart(ChartKind.LINE, "Taux de qualité", chartPeriods(kpi),
                            List.of(new Series("Taux de qualité", periodValues(kpi, Figures::qualityRate))),
                            true, goal.qualityTarget()),
                    qualityTable(kpi.granularity().label(), periodGroups(kpi), goal)));
        }

        sections.add(new Section("Qualité par équipe", null, null, qualityTable("Équipe", kpi.byShift(), goal)));
        return sections;
    }

    private Table qualityTable(String firstColumn, List<Group> groups, KpiThresholds goal) {
        List<Column> columns = List.of(
                new Column(firstColumn, CellKind.TEXT),
                new Column("Production", CellKind.INTEGER),
                new Column("Défauts", CellKind.INTEGER),
                new Column("Taux de qualité", CellKind.PERCENT_2),
                new Column("PPM", CellKind.INTEGER));
        List<Row> rows = groups.stream().map(g -> {
            Figures f = g.figures();
            Double ppm = f.ppm();
            return new Row(Arrays.asList(g.label(), f.produced(), f.defects(), f.qualityRate(),
                    ppm == null ? null : Math.round(ppm)), !goal.qualityOk(f));
        }).collect(Collectors.toCollection(ArrayList::new));
        return new Table(columns, rows);
    }

    // ---------------------------------------------------------------- anomalies

    /** The anomalies, then the forecasts, go right after the main breakdown. */
    private List<Section> withAnalysis(List<Section> sections, List<Anomaly> anomalies, List<Trend> forecasts) {
        List<Section> result = new ArrayList<>(sections);
        int at = Math.min(1, result.size());
        result.add(at, anomalySection(anomalies));
        if (forecasts != null) {
            result.add(at + 1, forecastSection(forecasts));
        }
        return result;
    }

    private Section forecastSection(List<Trend> trends) {
        String method = "Tendance des 15 derniers jours ouvrés de chaque ligne, prolongée sur les 5 prochains : "
                        + "elle se vérifie si rien ne change.";
        if (trends.isEmpty()) {
            return new Section(FORECAST_SECTION, "Aucune dégradation prévue. " + method, null, null);
        }
        StringBuilder note = new StringBuilder(method).append(" Actions préventives :");
        trends.stream().limit(MAX_RECOMMENDATIONS).forEach(t -> note.append("\n• ").append(t.line()).append(" – ")
                .append(t.cause()).append(". ").append(t.recommendation()));
        List<Column> columns = List.of(
                new Column("Ligne · indicateur", CellKind.TEXT),
                new Column("Tendance", CellKind.TEXT),
                new Column("Actuel", CellKind.TEXT),
                new Column("Dans 5 jours", CellKind.TEXT),
                new Column("Seuil", CellKind.TEXT),
                new Column("Statut", CellKind.TEXT));
        List<Row> rows = trends.stream().map(t -> new Row(Arrays.<Object>asList(
                t.line() + " · " + t.metric().label(), t.perDayText(), t.currentText(), t.forecastText(),
                t.limitText(), t.status().label() + (t.crossing() == null ? "" : " (" + t.crossingText() + ")")),
                t.threatened())).collect(Collectors.toCollection(ArrayList::new));
        return new Section(FORECAST_SECTION, note.toString(), null, new Table(columns, rows));
    }

    private Section anomalySection(List<Anomaly> anomalies) {
        String method = "Chaque jour est comparé aux 20 jours précédents de la même ligne.";
        if (anomalies.isEmpty()) {
            return new Section(ANOMALY_SECTION, "Aucune anomalie détectée sur la période. " + method, null, null);
        }
        StringBuilder note = new StringBuilder(method).append(" Pistes d’action :");
        anomalies.stream().limit(MAX_RECOMMENDATIONS).forEach(a -> note.append("\n• ")
                .append(a.date().format(DATE)).append(" ").append(a.line()).append(" – ")
                .append(a.cause()).append(". ").append(a.recommendation()));
        if (anomalies.size() > MAX_RECOMMENDATIONS) {
            note.append("\n(").append(anomalies.size() - MAX_RECOMMENDATIONS).append(" autres anomalies dans le tableau.)");
        }
        List<Column> columns = List.of(
                new Column("Jour · ligne · équipe", CellKind.TEXT),
                new Column("Indicateur", CellKind.TEXT),
                new Column("Valeur", CellKind.TEXT),
                new Column("Habituel", CellKind.TEXT),
                new Column("Niveau", CellKind.TEXT));
        List<Row> rows = anomalies.stream().map(a -> new Row(Arrays.<Object>asList(
                a.date().format(DATE) + " · " + a.line() + (a.shift() == null ? "" : " · " + a.shift()),
                a.metric().label(), a.valueText(), a.usualText(), a.severity().label()), a.critical()))
                .collect(Collectors.toCollection(ArrayList::new));
        return new Section(ANOMALY_SECTION, note.toString(), null, new Table(columns, rows));
    }

    // ---------------------------------------------------------------- helpers

    /** E.g. "Lignes sous l'objectif de réalisation (95,0 %) : L03." — only the target of this report. */
    private String belowTargetNote(KpiReport kpi, String targetName, double target, Predicate<Figures> below) {
        List<String> lines = kpi.byLine().stream().filter(g -> below.test(g.figures())).map(Group::label).toList();
        if (lines.isEmpty()) {
            return "Toutes les lignes atteignent " + targetName + " (" + fmt.pct(target, 1) + ").";
        }
        return "Lignes sous " + targetName + " (" + fmt.pct(target, 1) + ") : " + String.join(", ", lines) + ".";
    }

    private static List<String> chartPeriods(KpiReport kpi) {
        return kpi.trend().stream().map(p -> kpi.granularity().shortLabel(p.start())).toList();
    }

    private static List<Group> periodGroups(KpiReport kpi) {
        return kpi.trend().stream().map(p -> new Group(p.label(), p.label(), p.figures())).toList();
    }

    private static List<String> labels(List<Group> groups) {
        return groups.stream().map(Group::label).toList();
    }

    private static List<Number> values(List<Group> groups, Function<Figures, Number> value) {
        return groups.stream().map(g -> value.apply(g.figures())).toList();
    }

    private static List<Number> periodValues(KpiReport kpi, Function<Figures, Number> value) {
        return kpi.trend().stream().map(p -> value.apply(p.figures())).toList();
    }
}
