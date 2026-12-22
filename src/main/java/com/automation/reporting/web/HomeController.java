package com.automation.reporting.web;

import com.automation.reporting.anomaly.AnomalyService;
import com.automation.reporting.forecast.ForecastService;
import com.automation.reporting.kpi.KpiReport;
import com.automation.reporting.kpi.KpiService;
import com.automation.reporting.report.ReportType;
import com.automation.reporting.user.AppUser;
import com.automation.reporting.user.UserService;
import java.security.Principal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Home page: indicators of the last 7 days that have data and the lines below target.
 * Charts and filters are on the dashboard ({@link DashboardController}).
 */
@Controller
public class HomeController {

    private final KpiService kpiService;
    private final UserService userService;
    private final AnomalyService anomalyService;
    /** Forecasts shown on the home page (the others are on the dashboard). */
    private static final int HOME_FORECASTS = 3;

    private final ForecastService forecastService;
    private final String mode;

    public HomeController(KpiService kpiService, UserService userService, AnomalyService anomalyService,
                          ForecastService forecastService, @Value("${app.datasource.mode}") String mode) {
        this.forecastService = forecastService;
        this.kpiService = kpiService;
        this.userService = userService;
        this.anomalyService = anomalyService;
        this.mode = mode;
    }

    @GetMapping("/")
    public String home(Model model, Principal principal) {
        AppUser user = userService.getByUsername(principal.getName());
        boolean showProduction = user.canView(ReportType.PRODUCTION);
        boolean showQuality = user.canView(ReportType.QUALITE);
        model.addAttribute("showProduction", showProduction);
        model.addAttribute("showQuality", showQuality);
        model.addAttribute("mode", mode);
        KpiReport kpi = kpiService.latestDays(7).orElse(null);
        model.addAttribute("kpi", kpi);
        if (kpi != null) {
            model.addAttribute("anomalies", AnomalyService.visible(anomalyService.detect(kpi.from(), kpi.to(), null),
                    showProduction, showQuality));
            var forecasts = ForecastService.visible(forecastService.forecast(null), showProduction, showQuality);
            model.addAttribute("forecasts", forecasts);
            model.addAttribute("forecastCharts", ForecastCharts.of(forecasts, HOME_FORECASTS));
            model.addAttribute("horizon", forecastService.horizon());
        }
        return "index";
    }
}
