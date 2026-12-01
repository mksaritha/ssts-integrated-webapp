package org.sstamilschool.controller;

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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import org.sstamilschool.model.SstsAttendanceStatus;
import org.sstamilschool.service.AttendanceStatusService;

/**
 * Super-admin CRUD for the ssts_attendance_statuses lookup, under the
 * /superadmin/** URL space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") plus @PreAuthorize
 * here as defense in depth -- the same two-layer pattern the roles, calendar,
 * team, gallery and announcement modules use. Reachability is additionally gated
 * by the attendance-statuses row in ssts_feature_flags, which
 * FeatureFlagAuthorizationManager resolves from the first URL segment.
 *
 * <p>The ENTITY is the form object ({@code @ModelAttribute("status")}), the
 * controller validates and redirects with a flash, and the service persists.
 *
 * <p>{@code code} is the UNIQUE column and is what attendance entries and audit
 * rows key on, so renaming or deactivating a code changes the meaning of
 * historical data; the create/update validation therefore trims it rather than
 * storing stray whitespace, and the length limits are re-checked here because
 * the form's maxlength is client-side only.
 *
 * <p>No centralized exception handler exists in this project, so the two
 * expected failures are caught per method and turned into a readable flash
 * instead of a bare 500:
 * <ul>
 *   <li>{@link DataIntegrityViolationException} on create/update -- the
 *       uq_ssts_attendance_statuses_code race (two admins saving the same code
 *       concurrently, which a check-then-act pre-check cannot see) and the
 *       sort_order / not-blank CHECKs.</li>
 *   <li>{@link DataIntegrityViolationException} on delete -- the FK from
 *       attendance entries still referencing this status. Deactivating is the
 *       answer there, so the flash says so.</li>
 * </ul>
 */
@Controller
@RequestMapping("/superadmin/attendance-statuses")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AttendanceStatusAdminController {

    /** varchar(50) / varchar(100) in schema.sql; maxlength alone is client-side only. */
    static final int MAX_CODE_LENGTH = 50;
    static final int MAX_LABEL_LENGTH = 100;

    /** Matches the column DEFAULT, and chk_ssts_attendance_statuses_sort_order. */
    static final int DEFAULT_SORT_ORDER = 0;

    private final AttendanceStatusService attendanceStatusService;

    public AttendanceStatusAdminController(AttendanceStatusService attendanceStatusService) {
        this.attendanceStatusService = attendanceStatusService;
    }

    /**
     * Mass-assignment deny-list. The form object is the bound entity and the
     * form never renders id/createdAt/updatedAt, so a crafted POST could
     * otherwise set them: a client-supplied id on create would write one
     * status's data onto another's row, and created_at is server-managed (the
     * column is updatable = false anyway).
     *
     * <p>id is additionally re-set from the path variable on update, so the row
     * being changed is decided by the URL and never by the request body.
     */
    @InitBinder("status")
    void denyServerManagedFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("statuses", attendanceStatusService.findAll());
        return "superadmin/attendance-statuses/list";
    }

    @GetMapping("/new")
    public String newStatus(Model model) {
        // A fresh entity carries the column defaults (sortOrder 0, active true),
        // so the form opens with them ticked as the schema defines them.
        model.addAttribute("status", new SstsAttendanceStatus());
        return "superadmin/attendance-statuses/form";
    }

    @PostMapping
    public String create(@ModelAttribute("status") SstsAttendanceStatus status,
                         RedirectAttributes redirect) {
        normalise(status);
        String invalid = validate(status);
        if (invalid != null) {
            redirect.addFlashAttribute("error", invalid);
            return "redirect:/superadmin/attendance-statuses/new";
        }
        try {
            attendanceStatusService.save(status);
        } catch (DataIntegrityViolationException e) {
            // The unique-code check is check-then-act, so a concurrent create can
            // still win the race and trip uq_ssts_attendance_statuses_code at
            // flush. Translate it to the same friendly message, not a 500.
            redirect.addFlashAttribute("error",
                    "That code could not be saved: it may already be taken, or a value was rejected by the database.");
            return "redirect:/superadmin/attendance-statuses/new";
        }
        redirect.addFlashAttribute("message", "Attendance status \"" + status.getCode() + "\" created.");
        return "redirect:/superadmin/attendance-statuses";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        SstsAttendanceStatus status = attendanceStatusService.findById(id).orElse(null);
        if (status == null) {
            // Matches the app's convention: a missing row is "not found", not a 404.
            redirect.addFlashAttribute("error", "That attendance status no longer exists.");
            return "redirect:/superadmin/attendance-statuses";
        }
        model.addAttribute("status", status);
        return "superadmin/attendance-statuses/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("status") SstsAttendanceStatus form,
                         RedirectAttributes redirect) {
        SstsAttendanceStatus existing = attendanceStatusService.findById(id).orElse(null);
        if (existing == null) {
            redirect.addFlashAttribute("error", "That attendance status no longer exists.");
            return "redirect:/superadmin/attendance-statuses";
        }
        normalise(form);
        String invalid = validate(form);
        if (invalid != null) {
            redirect.addFlashAttribute("error", invalid);
            return "redirect:/superadmin/attendance-statuses/" + id + "/edit";
        }
        // Copy onto the LOADED row rather than saving the bound form object, so
        // the id comes from the URL and created_at stays the stored value.
        existing.setCode(form.getCode());
        existing.setLabel(form.getLabel());
        existing.setSortOrder(form.getSortOrder());
        existing.setIsExcused(form.isIsExcused());
        existing.setIsActive(form.isIsActive());
        try {
            attendanceStatusService.save(existing);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That status could not be saved: the code may already be taken, or a value was rejected by the database.");
            return "redirect:/superadmin/attendance-statuses/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Attendance status \"" + existing.getCode() + "\" updated.");
        return "redirect:/superadmin/attendance-statuses";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            boolean deleted = attendanceStatusService.deleteById(id);
            redirect.addFlashAttribute(
                    deleted ? "message" : "error",
                    deleted ? "Attendance status deleted." : "That attendance status no longer exists.");
        } catch (DataIntegrityViolationException e) {
            // Attendance entries reference the status, so the FK refuses the
            // delete. Deactivating keeps the history meaningful.
            redirect.addFlashAttribute("error",
                    "Attendance entries still use this status. Deactivate it instead of deleting it.");
        }
        return "redirect:/superadmin/attendance-statuses";
    }

    /**
     * Trims the two free-text columns and applies the sort-order default.
     *
     * <p>The sort-order default is load-bearing, not cosmetic: the form field is
     * a number input, so leaving it blank posts an empty string, which Spring
     * binds to a null Integer -- and sort_order is NOT NULL. Without this the
     * blank field becomes a constraint violation.
     */
    private void normalise(SstsAttendanceStatus status) {
        status.setCode(status.getCode() == null ? null : status.getCode().trim());
        status.setLabel(status.getLabel() == null ? null : status.getLabel().trim());
        if (status.getSortOrder() == null) {
            status.setSortOrder(DEFAULT_SORT_ORDER);
        }
    }

    /**
     * @return null when the status is saveable, otherwise the flash message to
     *         show the admin
     */
    private String validate(SstsAttendanceStatus status) {
        if (isBlank(status.getCode())) {
            return "Code is required.";
        }
        if (isBlank(status.getLabel())) {
            return "Label is required.";
        }
        if (status.getCode().length() > MAX_CODE_LENGTH) {
            return "Code must be at most " + MAX_CODE_LENGTH + " characters.";
        }
        if (status.getLabel().length() > MAX_LABEL_LENGTH) {
            return "Label must be at most " + MAX_LABEL_LENGTH + " characters.";
        }
        if (status.getSortOrder() < 0) {
            return "Sort order must be zero or greater.";
        }
        return null;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}