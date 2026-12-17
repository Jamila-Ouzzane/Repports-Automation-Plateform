package com.automation.reporting.web;

import com.automation.reporting.kpi.KpiService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Home page: indicators of the last 7 days that have data.
 * The full dashboard comes in phase 5.
 */
@Controller
public class HomeController {

    private final KpiService kpiService;
    private final String mode;

    public HomeController(KpiService kpiService, @Value("${app.datasource.mode}") String mode) {
        this.kpiService = kpiService;
        this.mode = mode;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("mode", mode);
        model.addAttribute("kpi", kpiService.latestDays(7).orElse(null));
        return "index";
    }
}
