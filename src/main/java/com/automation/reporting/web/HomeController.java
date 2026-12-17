package com.automation.reporting.web;

import com.automation.reporting.data.ProductionDataSource;
import com.automation.reporting.data.ProductionRecord;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Home page: a quick summary of the last 7 days that have data.
 * The full dashboard comes in phase 5.
 */
@Controller
public class HomeController {

    private final ProductionDataSource dataSource;
    private final String mode;

    public HomeController(ProductionDataSource dataSource, @Value("${app.datasource.mode}") String mode) {
        this.dataSource = dataSource;
        this.mode = mode;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("mode", mode);
        Optional<LocalDate> latest = dataSource.latestDate();
        model.addAttribute("hasData", latest.isPresent());
        if (latest.isEmpty()) {
            return "index";
        }

        LocalDate to = latest.get();
        LocalDate from = to.minusDays(6);
        List<ProductionRecord> records = dataSource.fetchProduction(from, to);

        int produced = records.stream().mapToInt(ProductionRecord::qtyProduced).sum();
        int target = records.stream().mapToInt(ProductionRecord::qtyTarget).sum();
        int defects = records.stream().mapToInt(ProductionRecord::qtyDefects).sum();

        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("recordCount", records.size());
        model.addAttribute("produced", produced);
        model.addAttribute("target", target);
        model.addAttribute("defects", defects);
        model.addAttribute("achievement", target == 0 ? 0 : 100.0 * produced / target);
        model.addAttribute("qualityRate", produced == 0 ? 0 : 100.0 * (produced - defects) / produced);
        return "index";
    }
}
