package com.automation.reporting.web;

import com.automation.reporting.data.ProductionDataSource;
import com.automation.reporting.history.ReportHistoryService;
import com.automation.reporting.history.ReportHistoryService.ReportFileMissingException;
import com.automation.reporting.history.ReportOrigin;
import com.automation.reporting.history.StoredReport;
import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportService.ReportRequestException;
import com.automation.reporting.report.ReportType;
import com.automation.reporting.user.AppUser;
import com.automation.reporting.user.UserService;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Reports: the history (all users, limited to the report types each one may see), and
 * generation (managers and administrators).
 */
@Controller
@RequestMapping("/reports")
public class ReportController {

    private static final Logger log = LoggerFactory.getLogger(ReportController.class);

    private final ReportHistoryService history;
    private final UserService userService;
    private final ProductionDataSource dataSource;

    public ReportController(ReportHistoryService history, UserService userService, ProductionDataSource dataSource) {
        this.history = history;
        this.userService = userService;
        this.dataSource = dataSource;
    }

    @GetMapping
    public String list(@RequestParam(required = false) ReportType type,
                       @RequestParam(required = false) ReportFormat format,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(defaultValue = "0") int page,
                       Model model, Principal principal) {
        AppUser user = userService.getByUsername(principal.getName());
        model.addAttribute("types", ReportHistoryService.visibleTypes(user));
        model.addAttribute("formats", ReportFormat.values());
        model.addAttribute("type", type);
        model.addAttribute("format", format);
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("filtered", type != null || format != null || from != null || to != null);
        model.addAttribute("reports", history.search(user, type, format, from, to, page));
        return "reports/list";
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable long id, Principal principal) {
        AppUser user = userService.getByUsername(principal.getName());
        // Same answer for "does not exist" and "not allowed": the history of other types stays hidden
        StoredReport report = history.findVisible(id, user)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return file(report.getFilename(), report.getFormat(), history.read(report));
    }

    @GetMapping("/new")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public String form(Model model, Principal principal) {
        AppUser user = userService.getByUsername(principal.getName());
        model.addAttribute("types", ReportHistoryService.visibleTypes(user));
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
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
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
            var result = history.generateAndStore(type, from, to, format,
                    user.getUsername(), user.getFullName(), ReportOrigin.MANUEL);
            return file(result.report().filename(), format, result.report().bytes());
        } catch (ReportRequestException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            redirect.addFlashAttribute("from", from);
            redirect.addFlashAttribute("to", to);
            redirect.addFlashAttribute("selectedType", type);
            redirect.addFlashAttribute("selectedFormat", format);
            return "redirect:/reports/new";
        }
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasRole('ADMIN')")
    public String delete(@PathVariable long id, RedirectAttributes redirect) {
        history.delete(id);
        redirect.addFlashAttribute("success", "Le rapport a été supprimé de l’historique.");
        return "redirect:/reports";
    }

    @ExceptionHandler(ReportFileMissingException.class)
    public String fileMissing(ReportFileMissingException e, RedirectAttributes redirect) {
        log.error(e.getMessage(), e);
        redirect.addFlashAttribute("error",
                "Le fichier de ce rapport n’est plus disponible sur le serveur. Générez-le à nouveau.");
        return "redirect:/reports";
    }

    private static ResponseEntity<byte[]> file(String filename, ReportFormat format, byte[] bytes) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(format.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(filename, StandardCharsets.UTF_8).build().toString())
                .body(bytes);
    }
}
