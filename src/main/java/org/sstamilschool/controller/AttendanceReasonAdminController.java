package org.sstamilschool.controller;

import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import org.sstamilschool.model.SstsAttendanceReason;
import org.sstamilschool.service.AttendanceReasonService;

/**
 * Super-admin CRUD for the ssts_attendance_reasons lookup, under the
 * /superadmin/** URL space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same shape RoleAdminController and the other
 * seven modules use.
 *
 * <p>{@code code} is the token attendance entries record, so it is the identity
 * of a reason rather than a label. It is validated for blankness and length here
 * (maxlength on the form is client-side only) and uniqueness is left to
 * uq_ssts_attendance_reasons_code, whose violation is caught below and turned
 * into a flash error rather than a 500.
 *
 * <p>Deleting a reason is safe for history: the FK from an attendance entry is
 * ON DELETE SET NULL, so the entry keeps its status and loses only the reason.
 */
@Controller
@RequestMapping("/superadmin/attendance-reasons")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AttendanceReasonAdminController {

    /** Mirrors the column limits in schema.sql, which the DB enforces anyway. */
    static final int CODE_MAX_LENGTH = 50;
    static final int LABEL_MAX_LENGTH = 100;

    private final AttendanceReasonService attendanceReasonService;

    public AttendanceReasonAdminController(AttendanceReasonService attendanceReasonService) {
        this.attendanceReasonService = attendanceReasonService;
    }

    /**
     * Mass-assignment deny-list. The form object is the bound entity, so without
     * this a client can post any of these even though the form never renders
     * them. id is server-managed (the URL carries it), and createdAt/updatedAt
     * are stamped by the entity's @PrePersist/@PreUpdate.
     */
    @InitBinder("reason")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("reasons", attendanceReasonService.findAll());
        return "superadmin/attendance-reasons/list";
    }

    @GetMapping("/new")
    public String newReason(Model model) {
        model.addAttribute("reason", new SstsAttendanceReason());
        return "superadmin/attendance-reasons/form";
    }

    @PostMapping
    public String create(@ModelAttribute("reason") SstsAttendanceReason reason,
                         @RequestParam(name = "isActive", required = false) Boolean isActive,
                         RedirectAttributes redirect) {
        String error = validate(reason);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/attendance-reasons/new";
        }
        try {
            reason.setId(null);
            reason.setIsActive(Boolean.TRUE.equals(isActive));
            attendanceReasonService.save(reason);
        } catch (DataIntegrityViolationException e) {
            // uq_ssts_attendance_reasons_code, plus the two not-blank CHECKs if
            // a future edit lets an empty string through. A message, not a 500.
            redirect.addFlashAttribute("error",
                    "That attendance reason code is already in use. Please pick another.");
            return "redirect:/superadmin/attendance-reasons/new";
        }
        redirect.addFlashAttribute("message", "Attendance reason created.");
        return "redirect:/superadmin/attendance-reasons";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        Optional<SstsAttendanceReason> found = attendanceReasonService.findById(id);
        if (found.isEmpty()) {
            // A missing row is "not found", not a 404, so it redirects to the list.
            return "redirect:/superadmin/attendance-reasons";
        }
        model.addAttribute("reason", found.get());
        return "superadmin/attendance-reasons/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("reason") SstsAttendanceReason form,
                         @RequestParam(name = "isActive", required = false) Boolean isActive,
                         RedirectAttributes redirect) {
        Optional<SstsAttendanceReason> found = attendanceReasonService.findById(id);
        if (found.isEmpty()) {
            redirect.addFlashAttribute("error", "Attendance reason not found.");
            return "redirect:/superadmin/attendance-reasons";
        }
        String error = validate(form);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/attendance-reasons/" + id + "/edit";
        }
        // Write onto the LOADED row, never the bound one: the form object has no
        // id (denied by the binder) and no createdAt, so saving it would either
        // insert a duplicate or lose the original creation stamp.
        SstsAttendanceReason reason = found.get();
        reason.setCode(form.getCode().trim());
        reason.setLabel(form.getLabel().trim());
        // isActive is read from the parameter, NOT from the bound entity: an
        // unchecked checkbox is ABSENT from the POST, and the entity field
        // defaults to true, so binding alone would make unticking impossible.
        reason.setIsActive(Boolean.TRUE.equals(isActive));
        try {
            attendanceReasonService.save(reason);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That attendance reason code is already in use. Please pick another.");
            return "redirect:/superadmin/attendance-reasons/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Attendance reason updated.");
        return "redirect:/superadmin/attendance-reasons";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        boolean deleted = attendanceReasonService.deleteById(id);
        redirect.addFlashAttribute(
                deleted ? "message" : "error",
                deleted ? "Attendance reason deleted." : "Attendance reason not found.");
        return "redirect:/superadmin/attendance-reasons";
    }

    /**
     * Returns a message when the bound reason is unusable, or null when it is
     * fine. Client-side required/maxlength is not enforcement, so the lengths are
     * re-checked here before the INSERT turns a CHECK or a truncation into an
     * opaque failure.
     */
    private String validate(SstsAttendanceReason reason) {
        if (isBlank(reason.getCode())) {
            return "Code is required.";
        }
        if (reason.getCode().trim().length() > CODE_MAX_LENGTH) {
            return "Code must be " + CODE_MAX_LENGTH + " characters or fewer.";
        }
        if (isBlank(reason.getLabel())) {
            return "Label is required.";
        }
        if (reason.getLabel().trim().length() > LABEL_MAX_LENGTH) {
            return "Label must be " + LABEL_MAX_LENGTH + " characters or fewer.";
        }
        return null;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}