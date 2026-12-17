package com.automation.reporting.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.automation.reporting.schedule.Frequency;
import com.automation.reporting.schedule.ReportSchedule;
import com.automation.reporting.schedule.ReportScheduleRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.DayOfWeek;
import java.time.LocalTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ScheduleAdminWebTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ReportScheduleRepository repository;

    @MockitoBean
    JavaMailSender mailSender;

    @BeforeEach
    void setUp() {
        when(mailSender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void adminCreatesAWeeklySending() throws Exception {
        mvc.perform(get("/admin/schedules/new")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Destinataires")));

        mvc.perform(post("/admin/schedules").with(csrf())
                        .param("name", "Qualité hebdo").param("type", "QUALITE").param("format", "EXCEL")
                        .param("frequency", "WEEKLY").param("time", "07:30").param("dayOfWeek", "MONDAY")
                        .param("dayOfMonth", "1").param("recipients", "qualite@example.com\nchef@example.com")
                        .param("enabled", "true"))
                .andExpect(redirectedUrl("/admin/schedules"));

        ReportSchedule saved = repository.findAll().stream()
                .filter(s -> s.getName().equals("Qualité hebdo")).findFirst().orElseThrow();
        assertThat(saved.getFrequency()).isEqualTo(Frequency.WEEKLY);
        assertThat(saved.getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
        assertThat(saved.getTime()).isEqualTo(LocalTime.of(7, 30));
        assertThat(saved.getRecipients()).containsExactly("qualite@example.com", "chef@example.com");
        assertThat(saved.getCreatedBy()).isEqualTo("admin");

        mvc.perform(get("/admin/schedules"))
                .andExpect(content().string(containsString("Chaque lundi à 07:30")))
                .andExpect(content().string(containsString("qualite@example.com")));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void invalidAddressIsShownOnTheForm() throws Exception {
        mvc.perform(post("/admin/schedules").with(csrf())
                        .param("name", "Test").param("type", "PRODUCTION").param("format", "PDF")
                        .param("frequency", "DAILY").param("time", "08:00")
                        .param("recipients", "chef@example.com, pas une adresse"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Adresse invalide : pas")));
        assertThat(repository.findAll()).noneMatch(s -> s.getName().equals("Test"));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void sendNowWithoutDataSaysSo() throws Exception {
        mvc.perform(post("/admin/schedules").with(csrf())
                        .param("name", "Vide").param("type", "PRODUCTION").param("format", "PDF")
                        .param("frequency", "DAILY").param("time", "08:00")
                        .param("recipients", "chef@example.com").param("enabled", "true"))
                .andExpect(redirectedUrl("/admin/schedules"));
        long id = repository.findAll().stream().filter(s -> s.getName().equals("Vide")).findFirst()
                .orElseThrow().getId();

        // The test database has no production data
        mvc.perform(post("/admin/schedules/" + id + "/run").with(csrf()))
                .andExpect(redirectedUrl("/admin/schedules"))
                .andExpect(flash().attribute("error", containsString("Aucun e-mail envoyé")));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void onlyAdministratorsManageSendings() throws Exception {
        mvc.perform(get("/admin/schedules")).andExpect(status().isForbidden());
    }
}
