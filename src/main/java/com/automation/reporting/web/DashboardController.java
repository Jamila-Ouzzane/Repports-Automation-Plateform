package com.automation.reporting.web;

import com.automation.reporting.anomaly.AnomalyService;
import com.automation.reporting.forecast.ForecastService;
import com.automation.reporting.forecast.Trend;
import java.util.List;
import com.automation.reporting.kpi.Granularity;
import com.automation.reporting.kpi.KpiReport;
import com.automation.reporting.kpi.KpiService;
import com.automation.reporting.report.ReportType;
import com.automation.reporting.user.AppUser;
import com.automation.reporting.user.UserService;
import java.security.Principal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Dashboard: indicators and charts for a period, optionally for one line.
 * Every logged-in user can open it; the production and quality parts are shown
 * according to the report types the user may see.
 */
@Controller
public class DashboardController {

    /** Longest period shown at once. */
    static final int MAX_DAYS = 366;
    /** Forecast rows (with their chart) shown on the dashboard. */
    static final int FORECAST_ROWS = 8;

    private final KpiService kpiService;
    private final UserService userService;
    private final AnomalyService anomalyService;
    private final ForecastService forecastService;

    public DashboardController(KpiService kpiService, UserService userService, AnomalyService anomalyService,
                               ForecastService forecastService) {
        this.forecastService = forecastService;
        this.kpiService = kpiService;
        this.userService = userService;
        this.anomalyService = anomalyService;
    }

    @GetMapping("/dashboard")
    public String dashboard(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                            @RequestParam(required = false) String line,
                            Principal principal, Model model) {
        AppUser user = userService.getByUsername(principal.getName());
        boolean showProduction = user.canView(ReportType.PRODUCTION);
        boolean showQuality = user.canView(ReportType.QUALITE);
        model.addAttribute("showProduction", showProduction);
        model.addAttribute("showQuality", showQuality);
        if (!showProduction && !showQuality) {
            return "dashboard";
        }

        Optional<LocalDate> latest = kpiService.latestDate();
        if (latest.isEmpty()) {
            return "dashboard";
        }
        LocalDate end = to != null ? to : latest.get();
        LocalDate start = from != null ? from : end.minusDays(29);
        if (end.isBefore(start)) {
            model.addAttribute("error", "La date de fin est avant la date de début.");
            start = end;
        } else if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_DAYS) {
            model.addAttribute("error", "La période est limitée à " + MAX_DAYS + " jours : seuls les "
                    + MAX_DAYS + " derniers jours sont affichés.");
            start = end.minusDays(MAX_DAYS - 1);
        }
        String selectedLine = line == null || line.isBlank() ? null : line;

        KpiReport kpi = kpiService.compute(start, end, Granularity.forRange(start, end), selectedLine);
        model.addAttribute("kpi", kpi);
        model.addAttribute("from", start);
        model.addAttribute("to", end);
        model.addAttribute("line", selectedLine);
        model.addAttribute("lines", kpiService.lines(start, end));
        model.addAttribute("latest", latest.get());
        model.addAttribute("presets", presets(latest.get()));
        model.addAttribute("charts", DashboardCharts.of(kpi));
        model.addAttribute("anomalies", AnomalyService.visible(anomalyService.detect(start, end, selectedLine),
                showProduction, showQuality));
        // Forecasts start after the last day with data: only shown when the period ends there
        if (end.equals(latest.get())) {
            List<Trend> trends = ForecastService.visible(forecastService.forecast(selectedLine), showProduction, showQuality);
            model.addAttribute("forecasts", trends);
            model.addAttribute("forecastCharts", ForecastCharts.of(trends, FORECAST_ROWS));
            model.addAttribute("horizon", forecastService.horizon());
        }
        return "dashboard";
    }

    /** Quick periods, relative to the most recent day with data. */
    private static Map<String, LocalDate[]> presets(LocalDate latest) {
        Map<String, LocalDate[]> presets = new LinkedHashMap<>();
        presets.put("7 jours", new LocalDate[]{latest.minusDays(6), latest});
        presets.put("30 jours", new LocalDate[]{latest.minusDays(29), latest});
        presets.put("Mois en cours", new LocalDate[]{latest.withDayOfMonth(1), latest});
        LocalDate previousMonth = latest.withDayOfMonth(1).minusMonths(1);
        presets.put("Mois précédent", new LocalDate[]{previousMonth, previousMonth.plusMonths(1).minusDays(1)});
        presets.put("12 mois", new LocalDate[]{latest.minusMonths(12).plusDays(1), latest});
        return presets;
    }
}
