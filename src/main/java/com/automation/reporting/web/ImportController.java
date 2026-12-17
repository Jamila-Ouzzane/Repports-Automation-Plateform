package com.automation.reporting.web;

import com.automation.reporting.importer.ImportBatch;
import com.automation.reporting.importer.ImportFileType;
import com.automation.reporting.importer.ImportService;
import java.io.IOException;
import java.security.Principal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Excel import, for managers and administrators. */
@Controller
@RequestMapping("/imports")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
public class ImportController {

    private final ImportService importService;
    private final String mode;

    public ImportController(ImportService importService, @Value("${app.datasource.mode}") String mode) {
        this.importService = importService;
        this.mode = mode;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("mode", mode);
        model.addAttribute("fileTypes", ImportFileType.values());
        model.addAttribute("batches", importService.recent());
        return "imports/list";
    }

    @PostMapping
    public String upload(@RequestParam ImportFileType type, @RequestParam("file") MultipartFile file,
                         Principal principal, RedirectAttributes redirect) throws IOException {
        if (file.isEmpty()) {
            redirect.addFlashAttribute("error", "Choisissez un fichier à importer.");
            return "redirect:/imports";
        }
        ImportBatch batch = importService.importFile(type, file.getOriginalFilename(), file.getBytes(),
                principal.getName());
        return "redirect:/imports/" + batch.getId();
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable long id, Model model) {
        model.addAttribute("batch", importService.get(id));
        return "imports/detail";
    }
}
