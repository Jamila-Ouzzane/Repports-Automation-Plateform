package com.automation.reporting.web.admin;

import com.automation.reporting.erp.ErpDiagnostics;
import com.automation.reporting.erp.ErpGateway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/** ERP connection settings (read from the configuration) and connection test, for administrators. */
@Controller
@RequestMapping("/admin/erp")
@PreAuthorize("hasRole('ADMIN')")
public class ErpAdminController {

    private final ErpGateway erp;
    private final ErpDiagnostics diagnostics;
    private final String mode;

    public ErpAdminController(ErpGateway erp, ErpDiagnostics diagnostics,
                              @Value("${app.datasource.mode}") String mode) {
        this.erp = erp;
        this.diagnostics = diagnostics;
        this.mode = mode;
    }

    @GetMapping
    public String page(Model model) {
        model.addAttribute("mode", mode);
        model.addAttribute("erp", erp.properties());
        model.addAttribute("hasDefectQuery", erp.hasDefectQuery());
        return "admin/erp";
    }

    @PostMapping("/test")
    public String test(Model model) {
        if (erp.isConfigured()) {
            model.addAttribute("result", diagnostics.run());
        }
        return page(model);
    }
}
