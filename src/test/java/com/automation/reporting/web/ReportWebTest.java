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
import com.automation.reporting.importer.ImportFileType;
import com.automation.reporting.importer.ImportService;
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
}
