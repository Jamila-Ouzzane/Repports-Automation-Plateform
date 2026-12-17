package com.automation.reporting.web.admin;

import com.automation.reporting.report.ReportType;
import com.automation.reporting.user.Role;
import com.automation.reporting.user.UserManagementException;
import com.automation.reporting.user.UserService;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** User management, for administrators only. */
@Controller
@RequestMapping("/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserAdminController {

    private final UserService userService;

    public UserAdminController(UserService userService) {
        this.userService = userService;
    }

    @ModelAttribute("roles")
    Role[] roles() {
        return Role.values();
    }

    @ModelAttribute("reportTypes")
    ReportType[] reportTypes() {
        return ReportType.values();
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("users", userService.findAll());
        return "admin/users";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("form", new UserForm());
        return "admin/user-form";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        model.addAttribute("form", UserForm.from(userService.get(id)));
        return "admin/user-form";
    }

    @PostMapping
    public String save(@Valid @ModelAttribute("form") UserForm form, BindingResult result,
                       Principal principal, RedirectAttributes redirect) {
        validatePassword(form, result);
        if (result.hasErrors()) {
            return "admin/user-form";
        }
        try {
            if (form.isNew()) {
                userService.create(form.getUsername(), form.getFullName(), form.getEmail(),
                        form.getRole(), form.getAllowedReports(), form.getPassword());
                redirect.addFlashAttribute("success", "Utilisateur « " + form.getUsername() + " » créé");
            } else {
                userService.update(form.getId(), form.getFullName(), form.getEmail(), form.getRole(),
                        form.getAllowedReports(), form.getPassword(), principal.getName());
                redirect.addFlashAttribute("success", "Utilisateur « " + form.getUsername() + " » modifié");
            }
        } catch (UserManagementException e) {
            if (e.getField() != null) {
                result.rejectValue(e.getField(), "user", e.getMessage());
            } else {
                result.reject("user", e.getMessage());
            }
            return "admin/user-form";
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/{id}/enable")
    public String enable(@PathVariable long id, Principal principal, RedirectAttributes redirect) {
        return setEnabled(id, true, principal, redirect);
    }

    @PostMapping("/{id}/disable")
    public String disable(@PathVariable long id, Principal principal, RedirectAttributes redirect) {
        return setEnabled(id, false, principal, redirect);
    }

    private String setEnabled(long id, boolean enabled, Principal principal, RedirectAttributes redirect) {
        try {
            userService.setEnabled(id, enabled, principal.getName());
            redirect.addFlashAttribute("success", enabled ? "Compte activé" : "Compte désactivé");
        } catch (UserManagementException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    private static void validatePassword(UserForm form, BindingResult result) {
        String password = form.getPassword();
        boolean blank = password == null || password.isBlank();
        if (form.isNew() && blank) {
            result.rejectValue("password", "required", "Mot de passe obligatoire");
        } else if (!blank && password.length() < UserService.MIN_PASSWORD_LENGTH) {
            result.rejectValue("password", "size",
                    "Au moins " + UserService.MIN_PASSWORD_LENGTH + " caractères");
        }
    }
}
