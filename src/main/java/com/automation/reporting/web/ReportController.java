package com.automation.reporting.web;

import com.automation.reporting.data.ProductionDataSource;
import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportService;
import com.automation.reporting.report.ReportService.GeneratedReport;
import com.automation.reporting.report.ReportService.ReportRequestException;
import com.automation.reporting.report.ReportType;
import com.automation.reporting.user.AppUser;
import com.automation.reporting.user.UserService;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Report generation, for managers and administrators, limited to the report types each user may see. */
@Controller
@RequestMapping("/reports")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
public class ReportController {

    private final ReportService reportService;
    private final UserService userService;
    private final ProductionDataSource dataSource;

    public ReportController(ReportService reportService, UserService userService, ProductionDataSource dataSource) {
        this.reportService = reportService;
        this.userService = userService;
        this.dataSource = dataSource;
    }

    @GetMapping("/new")
    public String form(Model model, Principal principal) {
        AppUser user = userService.getByUsername(principal.getName());
        List<ReportType> types = Arrays.stream(ReportType.values()).filter(user::canView).toList();
        model.addAttribute("types", types);
        model.addAttribute("formats", ReportFormat.values());

        // Default period: the month of the most recent data, up to that day
        LocalDate latest = dataSource.latestDate().orElse(LocalDate.now().minusDays(1));
        if (!model.containsAttribute("from")) {
            model.addAttribute("from", latest.withDayOfMonth(1));
            model.addAttribute("to", latest);
        }
        model.addAttribute("latest", dataSource.latestDate().orElse(null));
        return "reports/new";
    }

    @PostMapping("/generate")
    public Object generate(@RequestParam ReportType type,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                           @RequestParam ReportFormat format,
                           Principal principal, RedirectAttributes redirect) {
        AppUser user = userService.getByUsername(principal.getName());
        if (!user.canView(type)) {
            redirect.addFlashAttribute("error", "Vous n'avez pas accès au " + type.label().toLowerCase() + ".");
            return "redirect:/reports/new";
        }
        try {
            GeneratedReport report = reportService.generate(type, from, to, format, user.getFullName());
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(format.contentType()))
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename(report.filename(), StandardCharsets.UTF_8).build().toString())
                    .body(report.bytes());
        } catch (ReportRequestException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            redirect.addFlashAttribute("from", from);
            redirect.addFlashAttribute("to", to);
            redirect.addFlashAttribute("selectedType", type);
            redirect.addFlashAttribute("selectedFormat", format);
            return "redirect:/reports/new";
        }
    }
}
