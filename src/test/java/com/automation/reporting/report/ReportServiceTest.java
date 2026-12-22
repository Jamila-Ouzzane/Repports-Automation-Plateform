package com.automation.reporting.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.automation.reporting.anomaly.AnomalyProperties;
import com.automation.reporting.anomaly.AnomalyService;
import com.automation.reporting.data.DefectRecord;
import com.automation.reporting.forecast.ForecastProperties;
import com.automation.reporting.forecast.ForecastService;
import com.automation.reporting.data.MockDataSource;
import com.automation.reporting.data.ProductionDataSource;
import com.automation.reporting.data.ProductionRecord;
import com.automation.reporting.kpi.KpiReport;
import com.automation.reporting.kpi.KpiService;
import com.automation.reporting.kpi.KpiThresholds;
import com.automation.reporting.report.ReportService.GeneratedReport;
import com.automation.reporting.report.ReportService.ReportRequestException;
import com.automation.reporting.web.Formats;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;

/** Generates real PDF and Excel files from simulated data and reads them back. */
class ReportServiceTest {

    private static final LocalDate FROM = LocalDate.of(2026, 11, 1);
    private static final LocalDate TO = LocalDate.of(2026, 11, 30);
    private static final KpiThresholds THRESHOLDS = new KpiThresholds(0.95, 0.985);

    private static final ReportService SERVICE = service(new MockDataSource(42));

    private static ReportService service(ProductionDataSource dataSource) {
        Formats fmt = new Formats();
        return new ReportService(new KpiService(dataSource, THRESHOLDS), new ReportContentBuilder(fmt),
                new PdfReportRenderer(fmt), new ExcelReportRenderer(),
                new AnomalyService(dataSource, AnomalyProperties.defaults()),
                new ForecastService(dataSource, THRESHOLDS, ForecastProperties.defaults()));
    }

    @Test
    void bothReportsListTheAnomaliesOfTheirOwnFamily() {
        GeneratedReport production = SERVICE.generate(ReportType.PRODUCTION, FROM, TO, ReportFormat.EXCEL, "Responsable démo");
        GeneratedReport quality = SERVICE.generate(ReportType.QUALITE, FROM, TO, ReportFormat.EXCEL, "Responsable démo");

        var productionSection = production.content().section(ReportContentBuilder.ANOMALY_SECTION).orElseThrow();
        var qualitySection = quality.content().section(ReportContentBuilder.ANOMALY_SECTION).orElseThrow();
        // Second section, right after the main breakdown
        assertThat(production.content().sections().get(1)).isSameAs(productionSection);
        // The simulated month has breakdowns and quality incidents
        assertThat(productionSection.table().rows()).isNotEmpty()
                .allSatisfy(r -> assertThat(r.values().get(1)).isIn("Réalisation / objectif", "Temps d’arrêt"));
        assertThat(qualitySection.table().rows()).isNotEmpty()
                .allSatisfy(r -> assertThat(r.values().get(1)).isEqualTo("Taux de défaut"));
        assertThat(qualitySection.note()).contains("Pistes d’action", "Contrôler le poste");
    }

    @Test
    void forecastsOnlyInAReportEndingOnTheLastDayWithData() {
        LocalDate latest = LocalDate.now().minusDays(1);   // the mock source has data up to yesterday
        GeneratedReport recent = SERVICE.generate(ReportType.QUALITE, latest.minusDays(29), latest, ReportFormat.EXCEL, "Admin");
        GeneratedReport past = SERVICE.generate(ReportType.QUALITE, FROM, TO, ReportFormat.EXCEL, "Admin");

        var forecasts = recent.content().section(ReportContentBuilder.FORECAST_SECTION).orElseThrow();
        assertThat(recent.content().sections().get(2)).isSameAs(forecasts);
        assertThat(forecasts.note()).contains("prochains");
        if (forecasts.table() != null) {
            assertThat(forecasts.table().rows()).allSatisfy(r -> assertThat((String) r.values().getFirst()).contains("Taux de défaut"));
        }
        assertThat(past.content().section(ReportContentBuilder.FORECAST_SECTION)).isEmpty();
    }

    @Test
    void productionPdfContainsTitleSectionsAndFlaggedLines() throws Exception {
        GeneratedReport report = SERVICE.generate(ReportType.PRODUCTION, FROM, TO, ReportFormat.PDF, "Responsable démo");

        assertThat(report.filename()).isEqualTo("rapport-production_2026-11-01_2026-11-30.pdf");
        String text = pdfText(report.bytes());
        assertThat(text)
                .contains("Rapport de production")
                .contains("Période du 01/11/2026 au 30/11/2026")
                .contains("Responsable démo")
                .contains("Réalisation / objectif")
                .contains("Production par ligne")
                .contains("Évolution par jour")
                .contains("Production par équipe")
                .contains("Lignes sous l'objectif de réalisation")
                .contains("L03");
    }

    @Test
    void qualityPdfContainsPareto() throws Exception {
        GeneratedReport report = SERVICE.generate(ReportType.QUALITE, FROM, TO, ReportFormat.PDF, "Admin");

        String text = pdfText(report.bytes());
        assertThat(text).contains("Rapport qualité").contains("Défauts par type (Pareto)")
                .contains("Mauvais sertissage").contains("Qualité par ligne");
    }

    @Test
    void excelHasOneSheetPerSectionWithRealNumbers() throws Exception {
        GeneratedReport report = SERVICE.generate(ReportType.PRODUCTION, FROM, TO, ReportFormat.EXCEL, "Admin");
        KpiReport kpi = new KpiService(new MockDataSource(42), THRESHOLDS).compute(FROM, TO);

        assertThat(report.filename()).endsWith(".xlsx");
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(report.bytes()))) {
            List<String> names = new ArrayList<>();
            wb.forEach(sheet -> names.add(sheet.getSheetName()));
            assertThat(names).containsExactly("Synthèse", "Production par ligne", "Anomalies détectées", "Évolution par jour",
                    "Production par équipe", "Production par projet");

            // Lines table: header on row 7 (after title, note), 8 lines, numbers stored as numbers
            Sheet lines = wb.getSheet("Production par ligne");
            Row header = findRow(lines, "Ligne");
            assertThat(header.getCell(1).getStringCellValue()).isEqualTo("Production");
            double sum = 0;
            for (int r = header.getRowNum() + 1; r <= header.getRowNum() + 8; r++) {
                sum += lines.getRow(r).getCell(1).getNumericCellValue();
            }
            assertThat((long) sum).isEqualTo(kpi.total().produced());
            assertThat(lines.getRow(header.getRowNum() + 1).getCell(3).getCellStyle().getDataFormatString())
                    .isEqualTo("0.0%");
        }
    }

    @Test
    void qualityExcelStartsWithTheMostFrequentDefect() throws Exception {
        GeneratedReport report = SERVICE.generate(ReportType.QUALITE, FROM, TO, ReportFormat.EXCEL, "Admin");
        KpiReport kpi = new KpiService(new MockDataSource(42), THRESHOLDS).compute(FROM, TO);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(report.bytes()))) {
            Sheet pareto = wb.getSheet("Défauts par type (Pareto)");
            Row header = findRow(pareto, "Type de défaut");
            assertThat(pareto.getRow(header.getRowNum() + 1).getCell(0).getStringCellValue())
                    .isEqualTo(kpi.defectPareto().getFirst().defectType());
        }
    }

    @Test
    void singleDayReportLooksLikeTheExampleOfTheSpecification() throws Exception {
        LocalDate day = LocalDate.of(2026, 11, 30);
        GeneratedReport report = SERVICE.generate(ReportType.PRODUCTION, day, day, ReportFormat.PDF, "Admin");

        assertThat(report.filename()).isEqualTo("rapport-production_2026-11-30.pdf");
        assertThat(pdfText(report.bytes())).contains("Rapport de production - 30/11/2026").contains("Journée du 30/11/2026");
    }

    @Test
    void invalidRequestsAreRefused() {
        assertThatThrownBy(() -> SERVICE.generate(ReportType.PRODUCTION, TO, FROM, ReportFormat.PDF, "x"))
                .isInstanceOf(ReportRequestException.class).hasMessageContaining("avant");
        assertThatThrownBy(() -> SERVICE.generate(ReportType.PRODUCTION, FROM, FROM.plusDays(400), ReportFormat.PDF, "x"))
                .isInstanceOf(ReportRequestException.class).hasMessageContaining("366");

        ReportService empty = service(new ProductionDataSource() {
            public List<ProductionRecord> fetchProduction(LocalDate from, LocalDate to) {
                return List.of();
            }

            public List<DefectRecord> fetchDefects(LocalDate from, LocalDate to) {
                return List.of();
            }

            public Optional<LocalDate> latestDate() {
                return Optional.empty();
            }
        });
        assertThatThrownBy(() -> empty.generate(ReportType.PRODUCTION, FROM, TO, ReportFormat.PDF, "x"))
                .isInstanceOf(ReportRequestException.class).hasMessageContaining("Aucune donnée");
    }

    @Test
    void sheetNamesAreSafeAndUnique() {
        var used = new java.util.HashSet<String>();
        assertThat(ExcelReportRenderer.uniqueName("Production / ligne [A]", used)).doesNotContain("/", "[", "]");
        assertThat(ExcelReportRenderer.uniqueName("Une section dont le titre est vraiment beaucoup trop long", used))
                .hasSizeLessThanOrEqualTo(31);
        assertThat(ExcelReportRenderer.uniqueName("Synthèse", used)).isEqualTo("Synthèse");
        assertThat(ExcelReportRenderer.uniqueName("Synthèse", used)).isEqualTo("Synthèse (2)");
    }

    private static String pdfText(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        try {
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            StringBuilder text = new StringBuilder();
            for (int page = 1; page <= reader.getNumberOfPages(); page++) {
                text.append(extractor.getTextFromPage(page)).append('\n');
            }
            return text.toString();
        } finally {
            reader.close();
        }
    }

    private static Row findRow(Sheet sheet, String firstCell) {
        for (Row row : sheet) {
            if (row.getCell(0) != null && firstCell.equals(row.getCell(0).getStringCellValue())) {
                return row;
            }
        }
        throw new AssertionError("Ligne « " + firstCell + " » introuvable dans " + sheet.getSheetName());
    }
}
