package com.automation.reporting.web;

import com.automation.reporting.user.UserManagementException;
import com.automation.reporting.user.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Lets every logged-in user change their own password. */
@Controller
@RequestMapping("/account/password")
public class AccountController {

    public static class PasswordForm {
        @NotBlank(message = "Obligatoire")
        private String currentPassword;

        @NotBlank(message = "Obligatoire")
        @Size(min = UserService.MIN_PASSWORD_LENGTH, message = "Au moins 8 caractères")
        private String newPassword;

        private String confirmation;

        public String getCurrentPassword() {
            return currentPassword;
        }

        public void setCurrentPassword(String currentPassword) {
            this.currentPassword = currentPassword;
        }

        public String getNewPassword() {
            return newPassword;
        }

        public void setNewPassword(String newPassword) {
            this.newPassword = newPassword;
        }

        public String getConfirmation() {
            return confirmation;
        }

        public void setConfirmation(String confirmation) {
            this.confirmation = confirmation;
        }
    }

    private final UserService userService;

    public AccountController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public String form(Model model) {
        model.addAttribute("form", new PasswordForm());
        return "account/password";
    }

    @PostMapping
    public String change(@Valid @ModelAttribute("form") PasswordForm form, BindingResult result,
                         Principal principal, RedirectAttributes redirect) {
        if (form.getNewPassword() != null && !form.getNewPassword().equals(form.getConfirmation())) {
            result.rejectValue("confirmation", "mismatch", "Les deux mots de passe ne correspondent pas");
        }
        if (result.hasErrors()) {
            return "account/password";
        }
        try {
            userService.changeOwnPassword(principal.getName(), form.getCurrentPassword(), form.getNewPassword());
        } catch (UserManagementException e) {
            result.rejectValue(e.getField(), "user", e.getMessage());
            return "account/password";
        }
        redirect.addFlashAttribute("success", "Mot de passe modifié");
        return "redirect:/";
    }
}
