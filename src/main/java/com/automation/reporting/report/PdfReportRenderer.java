package com.automation.reporting.report;

import com.automation.reporting.report.ReportContent.CellKind;
import com.automation.reporting.report.ReportContent.Column;
import com.automation.reporting.report.ReportContent.Row;
import com.automation.reporting.report.ReportContent.Section;
import com.automation.reporting.report.ReportContent.Table;
import com.automation.reporting.report.ReportContent.Tile;
import com.automation.reporting.web.Formats;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Renders a report as PDF with JasperReports. The templates are in
 * src/main/resources/reports and are compiled once, on first use.
 */
@Component
public class PdfReportRenderer {

    static final int MAX_COLUMNS = 6;
    private static final int CHART_WIDTH = 535;
    private static final int CHART_HEIGHT = 200;

    private final Formats fmt;
    private volatile Templates templates;

    private record Templates(JasperReport main, JasperReport tiles, JasperReport table) {
    }

    public PdfReportRenderer(Formats fmt) {
        this.fmt = fmt;
    }

    public byte[] render(ReportContent content) {
        Templates t = templates();
        Map<String, Object> params = new HashMap<>();
        params.put("ReportTitle", content.title());
        params.put("PeriodLabel", content.periodLabel());
        params.put("GeneratedLabel", content.generatedLabel());
        params.put("Tiles", new JRMapCollectionDataSource(tiles(content.tiles())));
        params.put("TilesReport", t.tiles());
        params.put("TableReport", t.table());

        List<Map<String, ?>> sections = new ArrayList<>();
        for (Section section : content.sections()) {
            sections.add(section(section));
        }
        try {
            JasperPrint print = JasperFillManager.fillReport(t.main(), params, new JRMapCollectionDataSource(sections));
            return JasperExportManager.exportReportToPdf(print);
        } catch (JRException e) {
            throw new IllegalStateException("Échec de la génération du PDF", e);
        }
    }

    private List<Map<String, ?>> tiles(List<Tile> tiles) {
        List<Map<String, ?>> result = new ArrayList<>();
        for (Tile tile : tiles) {
            Map<String, Object> map = new HashMap<>();
            map.put("label", tile.label());
            map.put("value", tile.value());
            map.put("note", tile.note());
            map.put("alert", tile.alert());
            result.add(map);
        }
        return result;
    }

    private Map<String, ?> section(Section section) {
        Map<String, Object> map = new HashMap<>();
        map.put("title", section.title());
        map.put("note", section.note());
        map.put("chart", section.chart() == null ? null
                : ChartRenderer.render(section.chart(), CHART_WIDTH, CHART_HEIGHT));
        Table table = section.table();
        if (table != null) {
            List<Column> columns = table.columns();
            if (columns.size() > MAX_COLUMNS) {
                throw new IllegalArgumentException("Le modèle PDF accepte " + MAX_COLUMNS + " colonnes au maximum");
            }
            for (int i = 0; i < columns.size(); i++) {
                map.put("h" + (i + 1), columns.get(i).header());
                // Text columns are left-aligned, numbers right-aligned
                map.put("l" + (i + 1), columns.get(i).kind() == CellKind.TEXT);
            }
            List<Map<String, ?>> rows = new ArrayList<>();
            for (Row row : table.rows()) {
                Map<String, Object> cells = new HashMap<>();
                for (int i = 0; i < columns.size(); i++) {
                    cells.put("c" + (i + 1), format(row.values().get(i), columns.get(i).kind()));
                }
                cells.put("alert", row.alert());
                rows.add(cells);
            }
            map.put("rows", rows);
        }
        return map;
    }

    String format(Object value, CellKind kind) {
        if (value == null) {
            return "—";
        }
        return switch (kind) {
            case TEXT -> value.toString();
            case INTEGER -> fmt.num((Number) value);
            case SIGNED -> fmt.signed((Number) value);
            case PERCENT_1 -> fmt.pct(((Number) value).doubleValue(), 1);
            case PERCENT_2 -> fmt.pct(((Number) value).doubleValue(), 2);
        };
    }

    private Templates templates() {
        Templates t = templates;
        if (t == null) {
            synchronized (this) {
                if (templates == null) {
                    templates = new Templates(compile("report"), compile("tiles"), compile("table"));
                }
                t = templates;
            }
        }
        return t;
    }

    private static JasperReport compile(String name) {
        try (InputStream in = new ClassPathResource("reports/" + name + ".jrxml").getInputStream()) {
            return JasperCompileManager.compileReport(in);
        } catch (IOException | JRException e) {
            throw new IllegalStateException("Impossible de compiler le modèle " + name + ".jrxml", e);
        }
    }
}
