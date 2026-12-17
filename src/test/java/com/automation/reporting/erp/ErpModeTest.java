package com.automation.reporting.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.automation.reporting.data.ProductionDataSource;
import com.automation.reporting.kpi.KpiReport;
import com.automation.reporting.kpi.KpiService;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

/** The whole application running on the fake ERP. */
@SpringBootTest(properties = {
        "app.datasource.mode=erp",
        "app.erp.url=jdbc:h2:mem:erp-mode;MODE=DB2;DB_CLOSE_DELAY=-1;INIT=RUNSCRIPT FROM 'classpath:erp/fake-erp.sql'",
        "app.erp.queries.defects=" + ErpGatewayTest.DEFECTS
})
@AutoConfigureMockMvc
class ErpModeTest {

    @Autowired
    ProductionDataSource dataSource;

    @Autowired
    KpiService kpiService;

    @Autowired
    MockMvc mvc;

    @Test
    void indicatorsComeFromTheErp() {
        assertThat(dataSource).isInstanceOf(ErpDataSource.class);
        assertThat(dataSource.latestDate()).contains(LocalDate.of(2026, 12, 2));

        KpiReport kpi = kpiService.latestDays(7).orElseThrow();
        assertThat(kpi.total().produced()).isEqualTo(98 + 95 + 190 + 205);
        assertThat(kpi.total().target()).isEqualTo(600);
        assertThat(kpi.defectDetailTotal()).isEqualTo(10);
        assertThat(kpi.defectFilesDisagree()).isFalse();
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void adminTestsTheConnection() throws Exception {
        mvc.perform(get("/admin/erp"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tester la connexion")))
                .andExpect(content().string(containsString("lu dans l’ERP")));
        mvc.perform(post("/admin/erp/test").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Test réussi.")))
                .andExpect(content().string(containsString("4 lignes lues · 2 lignes de production · 588 pièces produites")))
                .andExpect(content().string(containsString("Mauvais sertissage")));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void onlyAdministratorsSeeTheErpPage() throws Exception {
        mvc.perform(get("/admin/erp")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void importPageSaysProductionComesFromTheErp() throws Exception {
        mvc.perform(get("/imports")).andExpect(content().string(containsString("lue directement dans l’ERP")));
    }
}
