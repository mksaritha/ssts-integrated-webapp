package org.sstamilschool.controller;

import java.util.List;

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

import org.sstamilschool.model.SstsEnrollmentHistory;
import org.sstamilschool.model.SstsEnrollmentReason;
import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.service.EnrollmentHistoryService;
import org.sstamilschool.service.EnrollmentReasonService;
import org.sstamilschool.service.StudentService;

/**
 * Super-admin CRUD for the ssts_enrollment_history table, under the
 * /superadmin/** URL space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the roles, calendar, team,
 * gallery, announcement, truancy-rules and other modules use.
 *
 * <p>One row is one enrollment spell: when the student entered, and if they have
 * since left, when, why and from where. entry_date and student_id are NOT NULL;
 * exit_date, exit_reason_id and exit_type are all nullable because an ACTIVE
 * student has not exited yet, so "still enrolled" is the absence of an exit, not
 * a flag.
 *
 * <p>The two associations (student, exit reason) are posted as plain ids and
 * resolved through StudentService / EnrollmentReasonService rather than bound
 * through the entity, which is the UserAdminController precedent for a
 * ManyToOne on a super-admin form. Binding "student.id" would instead let the
 * data binder's autoGrowNestedPaths hand us a brand-new, DETACHED
 * SstsStudent carrying nothing but the id -- the insert would work, but the row
 * in the model would have a null firstName/lastName, so the page that renders it
 * would show a blank student. Resolving the reference gives us the MANAGED
 * entity, and it also means an unknown id is a readable flash error instead of a
 * foreign-key 500.
 *
 * <p>Update loads the existing row and copies the mutable fields onto it rather
 * than trusting the bound entity. The @InitBinder deny-list removes id, so the
 * bound form object has no identity; saving it directly would either insert a
 * duplicate (id null) or, if id were allowed through, retarget someone else's
 * row with a crafted POST.
 */
@Controller
@RequestMapping("/superadmin/enrollment-history")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class EnrollmentHistoryAdminController {

    /**
     * The ssts_enrollment_history.exit_type vocabulary, which is the
     * chk_ssts_enrollment_history_exit_type CHECK. Stated once here and handed to
     * the form as a model attribute, so the <select> iterates these values rather
     * than repeating them as literals that could drift from the CHECK.
     */
    private static final List<String> EXIT_TYPES = List.of("withdrawal", "transfer", "graduation");

    private final EnrollmentHistoryService enrollmentHistoryService;
    private final StudentService studentService;
    private final EnrollmentReasonService enrollmentReasonService;

    public EnrollmentHistoryAdminController(EnrollmentHistoryService enrollmentHistoryService,
                                            StudentService studentService,
                                            EnrollmentReasonService enrollmentReasonService) {
        this.enrollmentHistoryService = enrollmentHistoryService;
        this.studentService = studentService;
        this.enrollmentReasonService = enrollmentReasonService;
    }

    /**
     * Mass-assignment deny-list. The form object is the bound
     * SstsEnrollmentHistory entity, so without this a client can post any of
     * these and have it bound even though the form never renders them. They are
     * all server-managed: createdAt/updatedAt are @PrePersist/@PreUpdate, and id
     * is the identity the update handler re-reads from the path.
     */
    @InitBinder("history")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("histories", enrollmentHistoryService.findAll());
        return "superadmin/enrollment-history/list";
    }

    @GetMapping("/new")
    public String newHistory(Model model) {
        model.addAttribute("history", new SstsEnrollmentHistory());
        addFormChoices(model);
        return "superadmin/enrollment-history/form";
    }

    @PostMapping
    public String create(@ModelAttribute("history") SstsEnrollmentHistory history,
                         @RequestParam(name = "studentId", required = false) Long studentId,
                         @RequestParam(name = "exitReasonId", required = false) Long exitReasonId,
                         RedirectAttributes redirect) {
        String error = validate(history);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/enrollment-history/new";
        }
        SstsStudent student = studentId == null ? null : studentService.findById(studentId).orElse(null);
        if (student == null) {
            redirect.addFlashAttribute("error", "Student is required.");
            return "redirect:/superadmin/enrollment-history/new";
        }
        SstsEnrollmentReason reason = exitReasonId == null ? null : enrollmentReasonService.findById(exitReasonId).orElse(null);
        if (exitReasonId != null && reason == null) {
            redirect.addFlashAttribute("error", "That enrollment reason could not be found.");
            return "redirect:/superadmin/enrollment-history/new";
        }
        history.setStudent(student);
        history.setExitReason(reason);
        normalizeBlankText(history);
        String failure = save(history);
        if (failure != null) {
            redirect.addFlashAttribute("error", failure);
            return "redirect:/superadmin/enrollment-history/new";
        }
        redirect.addFlashAttribute("message", "Enrollment history created.");
        return "redirect:/superadmin/enrollment-history";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        return enrollmentHistoryService.findById(id)
                .map(history -> {
                    model.addAttribute("history", history);
                    addFormChoices(model);
                    return "superadmin/enrollment-history/form";
                })
                // A missing row is "not found", not a 404: the same convention
                // every other module in this space uses.
                .orElseGet(() -> "redirect:/superadmin/enrollment-history");
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("history") SstsEnrollmentHistory form,
                         @RequestParam(name = "studentId", required = false) Long studentId,
                         @RequestParam(name = "exitReasonId", required = false) Long exitReasonId,
                         RedirectAttributes redirect) {
        String error = validate(form);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/enrollment-history/" + id + "/edit";
        }
        SstsStudent student = studentId == null ? null : studentService.findById(studentId).orElse(null);
        if (student == null) {
            redirect.addFlashAttribute("error", "Student is required.");
            return "redirect:/superadmin/enrollment-history/" + id + "/edit";
        }
        SstsEnrollmentReason reason = exitReasonId == null ? null : enrollmentReasonService.findById(exitReasonId).orElse(null);
        if (exitReasonId != null && reason == null) {
            redirect.addFlashAttribute("error", "That enrollment reason could not be found.");
            return "redirect:/superadmin/enrollment-history/" + id + "/edit";
        }
        SstsEnrollmentHistory existing = enrollmentHistoryService.findById(id).orElse(null);
        if (existing == null) {
            redirect.addFlashAttribute("error", "Enrollment history record not found.");
            return "redirect:/superadmin/enrollment-history";
        }
        copyMutableFields(form, existing, student, reason);
        String failure = save(existing);
        if (failure != null) {
            redirect.addFlashAttribute("error", failure);
            return "redirect:/superadmin/enrollment-history/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Enrollment history updated.");
        return "redirect:/superadmin/enrollment-history";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        boolean deleted = enrollmentHistoryService.deleteById(id);
        redirect.addFlashAttribute(
                deleted ? "message" : "error",
                deleted ? "Enrollment history record deleted." : "Enrollment history record not found.");
        return "redirect:/superadmin/enrollment-history";
    }

    /**
     * The dropdown sources, plus the exit_type vocabulary the form iterates. Both
     * are read here rather than in an @ModelAttribute method so they are only
     * queried on the two renders that need them.
     */
    private void addFormChoices(Model model) {
        model.addAttribute("students", studentService.findAll());
        model.addAttribute("reasons", enrollmentReasonService.findAll());
        model.addAttribute("exitTypes", EXIT_TYPES);
    }

    /**
     * The same rules the two CHECKs enforce, checked here so a bad value is a
     * readable message rather than a 500 -- prod runs ddl-auto=validate, which
     * does not verify constraints. The column limits are re-checked because the
     * form's maxlength is client-side only.
     */
    private String validate(SstsEnrollmentHistory history) {
        if (history.getEntryDate() == null) {
            return "Entry date must be filled in.";
        }
        if (history.getExitDate() != null && history.getExitDate().isBefore(history.getEntryDate())) {
            return "Exit date cannot be before the entry date.";
        }
        String exitType = history.getExitType();
        if (exitType != null && !exitType.isBlank() && !EXIT_TYPES.contains(exitType)) {
            return "Exit type must be one of: " + String.join(", ", EXIT_TYPES) + ".";
        }
        if (history.getPreviousSchool() != null && history.getPreviousSchool().length() > 255) {
            return "Previous school cannot be longer than 255 characters.";
        }
        return null;
    }

    /**
     * Saves and returns null on success, or the flash error text when the
     * database rejected the row. The CHECKs are the real guarantee (validate()
     * does not check constraints), so a crafted POST that slips past the
     * controller-side guards would otherwise be a bare 500.
     */
    private String save(SstsEnrollmentHistory history) {
        try {
            enrollmentHistoryService.save(history);
            return null;
        } catch (DataIntegrityViolationException e) {
            // student_id is NOT NULL with ON DELETE RESTRICT, so this is
            // specifically the foreign key on an unknown or deleted student.
            return "Those details were rejected by the database. The student must exist, and the exit date "
                    + "cannot be before the entry date.";
        }
    }

    /**
     * An empty text field arrives as "", which is not the same as NULL: it would
     * render as blank text in the list instead of a dash, and an empty exit_type
     * is not one of the three values chk_ssts_enrollment_history_exit_type
     * allows.
     */
    private void normalizeBlankText(SstsEnrollmentHistory history) {
        history.setExitType(blankToNull(history.getExitType()));
        history.setPreviousSchool(blankToNull(history.getPreviousSchool()));
        history.setNotes(blankToNull(history.getNotes()));
    }

    /**
     * The single copy of the mutable field list, used by update only. Create
     * binds straight onto a brand-new entity whose id was denied by the binder,
     * so there is nothing to copy. Never add a second copy of this list.
     */
    private void copyMutableFields(SstsEnrollmentHistory form,
                                   SstsEnrollmentHistory target,
                                   SstsStudent student,
                                   SstsEnrollmentReason reason) {
        target.setStudent(student);
        target.setEntryDate(form.getEntryDate());
        target.setExitDate(form.getExitDate());
        target.setExitReason(reason);
        target.setExitType(blankToNull(form.getExitType()));
        target.setPreviousSchool(blankToNull(form.getPreviousSchool()));
        target.setNotes(blankToNull(form.getNotes()));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}