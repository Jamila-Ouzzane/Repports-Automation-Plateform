package com.automation.reporting.report;

import com.automation.reporting.anomaly.AnomalyService;
import com.automation.reporting.forecast.ForecastService;
import com.automation.reporting.forecast.Trend;
import java.util.List;
import com.automation.reporting.kpi.KpiReport;
import com.automation.reporting.kpi.KpiService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;

/** Generates a report file (PDF or Excel) for a type and a period. */
@Service
public class ReportService {

    /** Longest period accepted for one report. */
    public static final int MAX_DAYS = 366;

    private final KpiService kpiService;
    private final ReportContentBuilder contentBuilder;
    private final PdfReportRenderer pdfRenderer;
    private final ExcelReportRenderer excelRenderer;
    private final AnomalyService anomalyService;
    private final ForecastService forecastService;

    public ReportService(KpiService kpiService, ReportContentBuilder contentBuilder,
                         PdfReportRenderer pdfRenderer, ExcelReportRenderer excelRenderer,
                         AnomalyService anomalyService, ForecastService forecastService) {
        this.forecastService = forecastService;
        this.kpiService = kpiService;
        this.anomalyService = anomalyService;
        this.contentBuilder = contentBuilder;
        this.pdfRenderer = pdfRenderer;
        this.excelRenderer = excelRenderer;
    }

    /** A generated file, ready to download. */
    public record GeneratedReport(String filename, ReportFormat format, byte[] bytes, ReportContent content) {
    }

    /** Thrown when the request cannot give a useful report (wrong dates, no data). */
    public static class ReportRequestException extends RuntimeException {
        public ReportRequestException(String message) {
            super(message);
        }
    }

    public GeneratedReport generate(ReportType type, LocalDate from, LocalDate to, ReportFormat format,
                                    String generatedBy) {
        if (from == null || to == null) {
            throw new ReportRequestException("Indiquez la date de début et la date de fin.");
        }
        if (to.isBefore(from)) {
            throw new ReportRequestException("La date de fin est avant la date de début.");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw new ReportRequestException("La période ne peut pas dépasser " + MAX_DAYS + " jours.");
        }
        KpiReport kpi = kpiService.compute(from, to);
        if (!kpi.hasData()) {
            throw new ReportRequestException("Aucune donnée de production pour cette période.");
        }

        // Forecasts start after the last day with data: only in a report that ends there
        List<Trend> forecasts = kpiService.latestDate().filter(to::equals).isPresent()
                ? forecastService.forecast(null) : null;
        ReportContent content = contentBuilder.build(type, kpi, anomalyService.detect(from, to, null), forecasts,
                generatedBy, LocalDateTime.now());
        byte[] bytes = switch (format) {
            case PDF -> pdfRenderer.render(content);
            case EXCEL -> excelRenderer.render(content);
        };
        return new GeneratedReport(filename(type, from, to, format), format, bytes, content);
    }

    /** E.g. rapport-production_2026-11-01_2026-11-30.pdf, or rapport-qualite_2026-11-30.xlsx for one day. */
    static String filename(ReportType type, LocalDate from, LocalDate to, ReportFormat format) {
        String period = from.equals(to) ? from.toString() : from + "_" + to;
        return "rapport-" + type.name().toLowerCase() + "_" + period + "." + format.extension();
    }
}
