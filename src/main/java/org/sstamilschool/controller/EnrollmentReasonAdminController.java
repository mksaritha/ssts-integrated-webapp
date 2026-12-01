package org.sstamilschool.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import org.sstamilschool.model.SstsEnrollmentReason;
import org.sstamilschool.service.EnrollmentReasonService;

@Controller
@RequestMapping("/superadmin/enrollment-reasons")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class EnrollmentReasonAdminController {

    private final EnrollmentReasonService enrollmentReasonService;

    public EnrollmentReasonAdminController(EnrollmentReasonService enrollmentReasonService) {
        this.enrollmentReasonService = enrollmentReasonService;
    }

    @InitBinder("reason")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("reasons", enrollmentReasonService.findAll());
        return "superadmin/enrollment-reasons/list";
    }

    @GetMapping("/new")
    public String newReason(Model model) {
        model.addAttribute("reason", new SstsEnrollmentReason());
        return "superadmin/enrollment-reasons/form";
    }

    @PostMapping
    public String create(@ModelAttribute("reason") SstsEnrollmentReason reason,
                         RedirectAttributes redirect) {
        if (isBlank(reason.getCode()) || isBlank(reason.getLabel())) {
            redirect.addFlashAttribute("error", "Code and label are required.");
            return "redirect:/superadmin/enrollment-reasons/new";
        }
        enrollmentReasonService.save(reason);
        redirect.addFlashAttribute("message", "Enrollment reason created.");
        return "redirect:/superadmin/enrollment-reasons";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        SstsEnrollmentReason reason = enrollmentReasonService.findById(id)
                .orElse(null);
        if (reason == null) {
            return "redirect:/superadmin/enrollment-reasons";
        }
        model.addAttribute("reason", reason);
        return "superadmin/enrollment-reasons/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("reason") SstsEnrollmentReason reason,
                         RedirectAttributes redirect) {
        if (isBlank(reason.getCode()) || isBlank(reason.getLabel())) {
            redirect.addFlashAttribute("error", "Code and label are required.");
            return "redirect:/superadmin/enrollment-reasons/" + id + "/edit";
        }
        SstsEnrollmentReason updated = enrollmentReasonService.findById(id)
                .map(existing -> {
                    existing.setCode(reason.getCode());
                    existing.setLabel(reason.getLabel());
                    existing.setIsActive(reason.isIsActive());
                    return enrollmentReasonService.save(existing);
                })
                .orElse(null);
        if (updated == null) {
            return "redirect:/superadmin/enrollment-reasons";
        }
        redirect.addFlashAttribute("message", "Enrollment reason updated.");
        return "redirect:/superadmin/enrollment-reasons";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        boolean deleted = enrollmentReasonService.deleteById(id);
        redirect.addFlashAttribute(
                deleted ? "message" : "error",
                deleted ? "Enrollment reason deleted." : "Enrollment reason not found.");
        return "redirect:/superadmin/enrollment-reasons";
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
