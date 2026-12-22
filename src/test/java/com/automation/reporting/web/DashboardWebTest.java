package com.automation.reporting.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import com.automation.reporting.generator.SampleFileGenerator;
import com.automation.reporting.importer.ImportFileType;
import com.automation.reporting.importer.ImportService;
import com.automation.reporting.kpi.KpiReport;
import com.automation.reporting.report.ReportType;
import com.automation.reporting.user.Role;
import com.automation.reporting.user.UserService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Set;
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
class DashboardWebTest {

    private static final LocalDate FROM = LocalDate.of(2026, 11, 2);
    private static final LocalDate TO = LocalDate.of(2026, 11, 14);

    @TempDir
    Path dir;

    @Autowired
    MockMvc mvc;

    @Autowired
    ImportService importService;

    @Autowired
    UserService userService;

    @BeforeEach
    void importTwoWeeks() throws Exception {
        new SampleFileGenerator(42).generate(FROM, TO, dir);
        String period = FROM + "_" + TO + ".xlsx";
        importService.importFile(ImportFileType.PRODUCTION, "p.xlsx",
                Files.readAllBytes(dir.resolve("production_" + period)), "manager");
        importService.importFile(ImportFileType.DEFAUTS, "d.xlsx",
                Files.readAllBytes(dir.resolve("defauts_" + period)), "manager");
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void defaultsToTheLast30DaysOfData() throws Exception {
        mvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("to", TO))
                .andExpect(model().attribute("from", TO.minusDays(29)))
                .andExpect(content().string(containsString("productionChart")))
                .andExpect(content().string(containsString("paretoChart")))
                .andExpect(content().string(containsString("drawDashboard(")))
                .andExpect(content().string(containsString("Anomalies détectées")))
                // The default period ends on the last day with data: forecasts are shown
                .andExpect(content().string(containsString("drawForecasts(")))
                .andExpect(content().string(containsString("Prévisions")));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void filtersOnOneLine() throws Exception {
        mvc.perform(get("/dashboard").param("from", FROM.toString()).param("to", TO.toString()).param("line", "L03"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("line", "L03"))
                .andExpect(content().string(not(containsString("lineAchievementChart"))))
                .andExpect(result -> {
                    KpiReport kpi = (KpiReport) result.getModelAndView().getModel().get("kpi");
                    org.assertj.core.api.Assertions.assertThat(kpi.byLine())
                            .extracting(KpiReport.Group::key).containsExactly("L03");
                });
    }

    @Test
    @WithMockUser(username = "op.prod", roles = "EMPLOYE")
    void employeeOnlySeesTheAllowedPart() throws Exception {
        userService.create("op.prod", "Opérateur", null, Role.EMPLOYE, Set.of(ReportType.PRODUCTION), "motdepasse");

        mvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("productionChart")))
                .andExpect(content().string(not(containsString("paretoChart"))))
                .andExpect(content().string(not(containsString("Taux de qualité"))))
                // Quality anomalies are hidden too
                .andExpect(content().string(not(containsString("Taux de défaut"))));
    }

    @Test
    @WithMockUser(username = "op.none", roles = "EMPLOYE")
    void userWithoutPermissionGetsAMessage() throws Exception {
        userService.create("op.none", "Opérateur", null, Role.EMPLOYE, Set.of(), "motdepasse");

        mvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Aucun type de rapport ne vous est autorisé")))
                .andExpect(content().string(not(containsString("productionChart"))));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void reversedDatesShowAnErrorInsteadOfFailing() throws Exception {
        mvc.perform(get("/dashboard").param("from", TO.toString()).param("to", FROM.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("La date de fin est avant la date de début")));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void chartDataIsWrittenAsJavaScript() throws Exception {
        mvc.perform(get("/dashboard").param("from", FROM.toString()).param("to", TO.toString()))
                .andExpect(content().string(containsString("\"labels\":[\"L01\",\"L02\"")))
                .andExpect(content().string(containsString("\"qualityTarget\":98.5")));
    }
}
