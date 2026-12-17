package com.automation.reporting.web;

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
    private final String mode;

    public HomeController(KpiService kpiService, UserService userService,
                          @Value("${app.datasource.mode}") String mode) {
        this.kpiService = kpiService;
        this.userService = userService;
        this.mode = mode;
    }

    @GetMapping("/")
    public String home(Model model, Principal principal) {
        AppUser user = userService.getByUsername(principal.getName());
        model.addAttribute("showProduction", user.canView(ReportType.PRODUCTION));
        model.addAttribute("showQuality", user.canView(ReportType.QUALITE));
        model.addAttribute("mode", mode);
        model.addAttribute("kpi", kpiService.latestDays(7).orElse(null));
        return "index";
    }
}
