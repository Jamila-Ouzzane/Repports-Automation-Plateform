package com.automation.reporting.web.admin;

import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportType;
import com.automation.reporting.schedule.Frequency;
import com.automation.reporting.schedule.RunStatus;
import com.automation.reporting.schedule.ScheduleException;
import com.automation.reporting.schedule.ScheduleService;
import com.automation.reporting.schedule.ScheduleService.RunResult;
import com.automation.reporting.user.AppUser;
import com.automation.reporting.user.UserService;
import java.security.Principal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

/** Automatic sendings of reports by email, for administrators only. */
@Controller
@RequestMapping("/admin/schedules")
@PreAuthorize("hasRole('ADMIN')")
public class ScheduleAdminController {

    private final ScheduleService scheduleService;
    private final UserService userService;
    private final Clock clock;

    public ScheduleAdminController(ScheduleService scheduleService, UserService userService, Clock clock) {
        this.scheduleService = scheduleService;
        this.userService = userService;
        this.clock = clock;
    }

    /** Times are those of the server: shown so that a wrong server time zone is noticed. */
    @ModelAttribute("serverTime")
    String serverTime() {
        ZonedDateTime now = ZonedDateTime.now(clock);
        return now.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) + " (fuseau " + now.getZone().getId()
                + ", UTC" + now.getOffset().getId().replace("Z", "+00:00") + ")";
    }

    @ModelAttribute("reportTypes")
    ReportType[] reportTypes() {
        return ReportType.values();
    }

    @ModelAttribute("formats")
    ReportFormat[] formats() {
        return ReportFormat.values();
    }

    @ModelAttribute("frequencies")
    Frequency[] frequencies() {
        return Frequency.values();
    }

    @ModelAttribute("weekDays")
    Map<DayOfWeek, String> weekDays() {
        Map<DayOfWeek, String> days = new LinkedHashMap<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            String name = day.getDisplayName(TextStyle.FULL, Locale.FRANCE);
            days.put(day, Character.toUpperCase(name.charAt(0)) + name.substring(1));
        }
        return days;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("schedules", scheduleService.findAll());
        return "admin/schedules";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("form", new ScheduleForm());
        return form(model);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        model.addAttribute("form", ScheduleForm.from(scheduleService.get(id)));
        return form(model);
    }

    @PostMapping
    public String save(@ModelAttribute("form") ScheduleForm form, BindingResult result, Model model,
                       Principal principal, RedirectAttributes redirect) {
        if (result.hasErrors()) {
            // Type conversion errors, e.g. an unreadable time
            return form(model);
        }
        try {
            if (form.getId() == null) {
                scheduleService.create(form.toRequest(), principal.getName());
                redirect.addFlashAttribute("success", "Envoi « " + form.getName().strip() + " » créé");
            } else {
                scheduleService.update(form.getId(), form.toRequest());
                redirect.addFlashAttribute("success", "Envoi « " + form.getName().strip() + " » modifié");
            }
        } catch (ScheduleException e) {
            if (e.getField() != null) {
                result.rejectValue(e.getField(), "schedule", e.getMessage());
            } else {
                result.reject("schedule", e.getMessage());
            }
            return form(model);
        }
        return "redirect:/admin/schedules";
    }

    @PostMapping("/{id}/run")
    public String runNow(@PathVariable long id, RedirectAttributes redirect) {
        RunResult result = scheduleService.runNow(id);
        redirect.addFlashAttribute(result.status() == RunStatus.ENVOYE ? "success" : "error", result.message());
        return "redirect:/admin/schedules";
    }

    @PostMapping("/{id}/enable")
    public String enable(@PathVariable long id, RedirectAttributes redirect) {
        scheduleService.setEnabled(id, true);
        redirect.addFlashAttribute("success", "Envoi activé");
        return "redirect:/admin/schedules";
    }

    @PostMapping("/{id}/disable")
    public String disable(@PathVariable long id, RedirectAttributes redirect) {
        scheduleService.setEnabled(id, false);
        redirect.addFlashAttribute("success", "Envoi suspendu");
        return "redirect:/admin/schedules";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id, RedirectAttributes redirect) {
        scheduleService.delete(id);
        redirect.addFlashAttribute("success", "Envoi supprimé");
        return "redirect:/admin/schedules";
    }

    private String form(Model model) {
        // Users with an email address, to add them as recipients in one click
        List<AppUser> withEmail = userService.findAll().stream()
                .filter(u -> u.isEnabled() && u.getEmail() != null && !u.getEmail().isBlank())
                .toList();
        model.addAttribute("usersWithEmail", withEmail);
        return "admin/schedule-form";
    }
}
