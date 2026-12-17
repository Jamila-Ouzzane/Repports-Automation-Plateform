package com.automation.reporting.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.automation.reporting.generator.SampleFileGenerator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ImportWebTest {

    @TempDir
    Path dir;

    @Autowired
    MockMvc mvc;

    @Test
    @WithMockUser(username = "employe", roles = "EMPLOYE")
    void employeeCannotImport() throws Exception {
        mvc.perform(get("/imports")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void managerImportsAValidFile() throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 1);
        new SampleFileGenerator(42).generate(day, day, dir);
        byte[] content = Files.readAllBytes(dir.resolve("production_" + day + "_" + day + ".xlsx"));

        MvcResult result = mvc.perform(multipart("/imports").file(new MockMultipartFile("file", "prod.xlsx",
                                null, content))
                        .param("type", "PRODUCTION").with(csrf()))
                .andExpect(redirectedUrlPattern("/imports/*"))
                .andReturn();

        mvc.perform(get(result.getResponse().getRedirectedUrl()))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Fichier valide")))
                .andExpect(content().string(Matchers.containsString("24")));
        mvc.perform(get("/imports"))
                .andExpect(content().string(Matchers.containsString("prod.xlsx")));
        mvc.perform(get("/"))
                .andExpect(content().string(Matchers.containsString("7 derniers jours")));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void rejectedFileShowsItsErrors() throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 1);
        new SampleFileGenerator(42).generate(day, day, dir);
        byte[] content = Files.readAllBytes(dir.resolve("invalid/01_colonne_manquante.xlsx"));

        MvcResult result = mvc.perform(multipart("/imports").file(new MockMultipartFile("file", "bad.xlsx",
                                null, content))
                        .param("type", "PRODUCTION").with(csrf()))
                .andReturn();

        mvc.perform(get(result.getResponse().getRedirectedUrl()))
                .andExpect(content().string(Matchers.containsString("Fichier rejeté")))
                .andExpect(content().string(Matchers.containsString("colonne Production_Date manquante")));
    }

    @Test
    @WithMockUser(username = "employe", roles = "EMPLOYE")
    void homePageInvitesToImportWhenThereIsNoData() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Aucune donnée de production")));
    }
}
