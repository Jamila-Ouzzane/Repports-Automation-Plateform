package com.automation.reporting.web.admin;

import com.automation.reporting.report.ReportType;
import com.automation.reporting.user.AppUser;
import com.automation.reporting.user.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.HashSet;
import java.util.Set;

/** Create / edit user form. The password is required on creation and optional on edit. */
public class UserForm {

    private Long id;

    @NotBlank(message = "Identifiant obligatoire")
    @Pattern(regexp = "[A-Za-z0-9._-]{3,50}",
            message = "3 à 50 caractères : lettres, chiffres, point, tiret ou tiret bas")
    private String username;

    @NotBlank(message = "Nom obligatoire")
    @Size(max = 100, message = "100 caractères maximum")
    private String fullName;

    @Email(message = "Adresse email invalide")
    @Size(max = 150, message = "150 caractères maximum")
    private String email;

    @NotNull(message = "Rôle obligatoire")
    private Role role = Role.EMPLOYE;

    private Set<ReportType> allowedReports = new HashSet<>();

    private String password;

    public static UserForm from(AppUser user) {
        UserForm form = new UserForm();
        form.id = user.getId();
        form.username = user.getUsername();
        form.fullName = user.getFullName();
        form.email = user.getEmail();
        form.role = user.getRole();
        form.allowedReports = new HashSet<>(user.getAllowedReports());
        return form;
    }

    public boolean isNew() {
        return id == null;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Set<ReportType> getAllowedReports() {
        return allowedReports;
    }

    public void setAllowedReports(Set<ReportType> allowedReports) {
        this.allowedReports = allowedReports == null ? new HashSet<>() : allowedReports;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
