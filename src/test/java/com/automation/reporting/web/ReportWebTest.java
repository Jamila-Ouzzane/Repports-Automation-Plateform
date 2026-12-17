package com.automation.reporting.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.automation.reporting.generator.SampleFileGenerator;
import com.automation.reporting.history.ReportHistoryService;
import com.automation.reporting.history.ReportOrigin;
import com.automation.reporting.history.ReportStorageProperties;
import com.automation.reporting.history.StoredReport;
import com.automation.reporting.history.StoredReportRepository;
import com.automation.reporting.importer.ImportFileType;
import com.automation.reporting.importer.ImportService;
import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportType;
import com.automation.reporting.user.Role;
import com.automation.reporting.user.UserService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Set;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReportWebTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    @TempDir
    Path dir;

    @Autowired
    MockMvc mvc;

    @Autowired
    ImportService importService;

    @Autowired
    UserService userService;

    @Autowired
    ReportHistoryService history;

    @Autowired
    StoredReportRepository storedReports;

    @Autowired
    ReportStorageProperties storage;

    @BeforeEach
    void importOneDay() throws Exception {
        new SampleFileGenerator(42).generate(DAY, DAY, dir);
        importService.importFile(ImportFileType.PRODUCTION, "p.xlsx",
                Files.readAllBytes(dir.resolve("production_" + DAY + "_" + DAY + ".xlsx")), "manager");
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void managerDownloadsAPdf() throws Exception {
        mvc.perform(get("/reports/new")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Rapport qualité")));

        byte[] pdf = mvc.perform(post("/reports/generate").with(csrf())
                        .param("type", "PRODUCTION").param("format", "PDF")
                        .param("from", DAY.toString()).param("to", DAY.toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition",
                        Matchers.containsString("rapport-production_2026-12-01.pdf")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void periodWithoutDataShowsAnError() throws Exception {
        mvc.perform(post("/reports/generate").with(csrf())
                        .param("type", "PRODUCTION").param("format", "EXCEL")
                        .param("from", "2020-01-01").param("to", "2020-01-31"))
                .andExpect(redirectedUrl("/reports/new"))
                .andExpect(flash().attribute("error", "Aucune donnée de production pour cette période."));
    }

    @Test
    @WithMockUser(username = "chef.prod", roles = "MANAGER")
    void managerOnlyGetsTheReportTypesTheyAreAllowed() throws Exception {
        userService.create("chef.prod", "Chef production", null, Role.MANAGER, Set.of(ReportType.PRODUCTION), "motdepasse");

        mvc.perform(get("/reports/new"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("value=\"QUALITE\""))));
        mvc.perform(post("/reports/generate").with(csrf())
                        .param("type", "QUALITE").param("format", "PDF")
                        .param("from", DAY.toString()).param("to", DAY.toString()))
                .andExpect(redirectedUrl("/reports/new"))
                .andExpect(flash().attribute("error", Matchers.containsString("pas accès")));
    }

    @Test
    @WithMockUser(username = "employe", roles = "EMPLOYE")
    void employeeCannotGenerateReports() throws Exception {
        mvc.perform(get("/reports/new")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void generatedReportsAppearInTheHistory() throws Exception {
        mvc.perform(post("/reports/generate").with(csrf())
                        .param("type", "PRODUCTION").param("format", "EXCEL")
                        .param("from", DAY.toString()).param("to", DAY.toString()))
                .andExpect(status().isOk());

        StoredReport stored = storedReports.findAll().getLast();
        assertThat(stored.getFilename()).isEqualTo("rapport-production_2026-12-01.xlsx");
        mvc.perform(get("/reports"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("/reports/" + stored.getId() + "/download")))
                .andExpect(content().string(Matchers.containsString("01/12/2026")));
        mvc.perform(get("/reports/" + stored.getId() + "/download"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        Matchers.containsString("rapport-production_2026-12-01.xlsx")));
    }

    @Test
    @WithMockUser(username = "op.hist", roles = "EMPLOYE")
    void employeeDownloadsOnlyAllowedReports() throws Exception {
        userService.create("op.hist", "Opérateur", null, Role.EMPLOYE, Set.of(ReportType.PRODUCTION), "motdepasse");
        long production = history.generateAndStore(ReportType.PRODUCTION, DAY, DAY, ReportFormat.PDF,
                "manager", "Manager", ReportOrigin.MANUEL).entry().getId();
        long quality = history.generateAndStore(ReportType.QUALITE, DAY, DAY, ReportFormat.PDF,
                "manager", "Manager", ReportOrigin.MANUEL).entry().getId();

        mvc.perform(get("/reports"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("/reports/" + production + "/download")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("/reports/" + quality + "/download"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Générer un rapport"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Supprimer"))));
        mvc.perform(get("/reports/" + production + "/download")).andExpect(status().isOk());
        mvc.perform(get("/reports/" + quality + "/download")).andExpect(status().isNotFound());
        mvc.perform(get("/reports/999999/download")).andExpect(status().isNotFound());
        mvc.perform(post("/reports/" + production + "/delete").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void adminDeletesAReport() throws Exception {
        long id = history.generateAndStore(ReportType.PRODUCTION, DAY, DAY, ReportFormat.EXCEL,
                "admin", "Admin", ReportOrigin.MANUEL).entry().getId();

        mvc.perform(post("/reports/" + id + "/delete").with(csrf()))
                .andExpect(redirectedUrl("/reports"));
        assertThat(storedReports.findById(id)).isEmpty();
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void missingFileShowsAMessage() throws Exception {
        StoredReport report = history.generateAndStore(ReportType.PRODUCTION, DAY, DAY, ReportFormat.EXCEL,
                "admin", "Admin", ReportOrigin.MANUEL).entry();
        Files.delete(storage.storageDir().resolve(report.getStoragePath()));

        mvc.perform(get("/reports/" + report.getId() + "/download"))
                .andExpect(redirectedUrl("/reports"))
                .andExpect(flash().attribute("error", Matchers.containsString("plus disponible")));
    }
}
