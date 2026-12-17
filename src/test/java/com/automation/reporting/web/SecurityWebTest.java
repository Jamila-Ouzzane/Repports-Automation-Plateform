package com.automation.reporting.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

import com.automation.reporting.report.ReportType;
import com.automation.reporting.user.AppUser;
import com.automation.reporting.user.Role;
import com.automation.reporting.user.UserService;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SecurityWebTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    UserService userService;

    @Test
    void anonymousUserIsSentToLoginPage() throws Exception {
        mvc.perform(get("/")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Se connecter")));
    }

    @Test
    void loginWithDatabaseUser() throws Exception {
        mvc.perform(formLogin().user("admin").password("admin"))
                .andExpect(authenticated().withRoles("ADMIN"));
        mvc.perform(formLogin().user("manager").password("manager"))
                .andExpect(authenticated().withRoles("MANAGER"));
        mvc.perform(formLogin().user("admin").password("wrong"))
                .andExpect(unauthenticated());
    }

    @Test
    @WithMockUser(username = "employe", roles = "EMPLOYE")
    void employeeCannotOpenAdminPages() throws Exception {
        mvc.perform(get("/admin/users")).andExpect(status().isForbidden());
        mvc.perform(get("/")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void managerCannotOpenAdminPages() throws Exception {
        mvc.perform(get("/admin/users")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void adminSeesUserList() throws Exception {
        mvc.perform(get("/admin/users")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("manager")));
        mvc.perform(get("/admin/users/new")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void adminCreatesUser() throws Exception {
        mvc.perform(post("/admin/users").with(csrf())
                        .param("username", "s.bennani")
                        .param("fullName", "Sara Bennani")
                        .param("email", "s.bennani@example.com")
                        .param("role", "MANAGER")
                        .param("allowedReports", "PRODUCTION", "QUALITE")
                        .param("password", "motdepasse"))
                .andExpect(redirectedUrl("/admin/users"));

        AppUser created = userService.getByUsername("s.bennani");
        assertThat(created.getRole()).isEqualTo(Role.MANAGER);
        assertThat(created.getAllowedReports()).containsExactlyInAnyOrder(ReportType.PRODUCTION, ReportType.QUALITE);
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void invalidUserFormIsShownAgainWithErrors() throws Exception {
        mvc.perform(post("/admin/users").with(csrf())
                        .param("username", "x")
                        .param("fullName", "")
                        .param("role", "EMPLOYE")
                        .param("password", "court"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "username", "fullName", "password"));
    }
}
