package org.sstamilschool.controller;

import java.util.Optional;
import java.util.regex.Pattern;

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

import org.sstamilschool.model.SstsSchedule;
import org.sstamilschool.model.SstsSection;
import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.service.ScheduleService;
import org.sstamilschool.service.SectionService;
import org.sstamilschool.service.StudentService;

/**
 * Super-admin CRUD for student schedules, under the /superadmin/** URL space.
 * Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the roles, calendar, team, gallery
 * and announcement modules use.
 *
 * <p>Uncached, matching ScheduleService: a schedule is administrative SIS state
 * read once per page view over a handful of rows, so a cached copy could only
 * show a stale enrolment. That is also why there is no @CacheEvict: there is
 * nothing cached to evict.
 *
 * <h2>References are posted as ids, not as bound entities</h2>
 * The student and section pickers post plain {@code studentId} / {@code
 * sectionId}, exactly as SectionAdminController posts {@code courseId} /
 * {@code teacherId}. The form never renders {@code student.id} or
 * {@code section.id}, so a crafted POST cannot carry a whole {@link SstsStudent}
 * or {@link SstsSection} onto the binder -- which matters because both are
 * {@code @ManyToOne(fetch = LAZY)}, so a hand-built stub would reach {@code
 * save()} as a detached entity holding nothing but an id. Each id is instead
 * re-resolved through {@link StudentService#findById(Long)} / {@link
 * SectionService#findById(Long)}, so a reference can never dangle and a deleted
 * student or section becomes a readable message rather than a NOT NULL
 * violation at flush.
 *
 * <h2>The row id always comes from the path, never the body</h2>
 * {@link #update(Long, SstsSchedule, Long, Long, RedirectAttributes)} loads the
 * stored row by its path variable and copies the editable fields onto it, so
 * {@code id} is not bound at all (see {@link #denyImmutableFields}) and a
 * crafted {@code id} param cannot retarget the write onto another row.
 *
 * <p>Withdrawing an enrolment is a flip of {@code is_active}, not a delete: the
 * unique constraint over (student, section, year, term) is part of the term's
 * history, and both join columns are ON DELETE RESTRICT.
 */
@Controller
@RequestMapping("/superadmin/schedules")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class ScheduleAdminController {

    private static final String LIST_URL = "/superadmin/schedules";
    private static final String NEW_URL = "/superadmin/schedules/new";

    /**
     * The academic-year format the school uses everywhere else
     * ({@code ssts_sections.academic_year}, {@code ssts_grades.academic_year} and
     * the {@code AcademicYear} util all agree on it), re-checked here because the
     * form's {@code pattern} is client-side only.
     */
    private static final Pattern ACADEMIC_YEAR = Pattern.compile("^[0-9]{4}-[0-9]{4}$");

    /** Column limits from the entity, re-checked for the same reason. */
    private static final int TERM_MAX_LENGTH = 50;
    private static final int ACADEMIC_YEAR_MAX_LENGTH = 9;

    private final ScheduleService scheduleService;
    private final StudentService studentService;
    private final SectionService sectionService;

    public ScheduleAdminController(ScheduleService scheduleService,
                                   StudentService studentService,
                                   SectionService sectionService) {
        this.scheduleService = scheduleService;
        this.studentService = studentService;
        this.sectionService = sectionService;
    }

    /**
     * Mass-assignment deny-list. {@code id}, {@code createdAt} and {@code
     * updatedAt} are server-managed: the row id is taken from the path variable
     * on update and the timestamps are owned by the entity's
     * {@code @PrePersist}/{@code @PreUpdate} hooks. Without this a crafted POST
     * could set all three even though the form never renders them.
     */
    @InitBinder("schedule")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("schedules", scheduleService.findAll());
        return "superadmin/schedules/list";
    }

    @GetMapping("/new")
    public String newSchedule(Model model) {
        model.addAttribute("schedule", new SstsSchedule());
        addFormOptions(model);
        return "superadmin/schedules/form";
    }

    @PostMapping
    public String create(@ModelAttribute("schedule") SstsSchedule schedule,
                         @RequestParam(name = "studentId", required = false) Long studentId,
                         @RequestParam(name = "sectionId", required = false) Long sectionId,
                         RedirectAttributes redirect) {
        String error = validate(schedule, studentId, sectionId);
        if (error == null) {
            error = resolveReferences(schedule, studentId, sectionId);
        }
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:" + NEW_URL;
        }
        try {
            scheduleService.save(schedule);
        } catch (DataIntegrityViolationException e) {
            // Both references were resolved a moment ago, so what is left is the
            // unique (student, section, year, term) constraint -- this student is
            // already in this section this term -- plus the year/term CHECKs the
            // database owns. Translate it instead of letting it become a 500.
            redirect.addFlashAttribute("error",
                    "That schedule could not be saved. This student may already be "
                    + "enrolled in that section for this term.");
            return "redirect:" + NEW_URL;
        }
        redirect.addFlashAttribute("message", "Schedule created.");
        return "redirect:" + LIST_URL;
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        Optional<SstsSchedule> schedule = scheduleService.findById(id);
        if (schedule.isEmpty()) {
            // A missing row is "not found", not a 404 -- the same answer the other
            // modules give, so a stale bookmark lands on the list.
            return "redirect:" + LIST_URL;
        }
        model.addAttribute("schedule", schedule.get());
        addFormOptions(model);
        return "superadmin/schedules/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("schedule") SstsSchedule form,
                         @RequestParam(name = "studentId", required = false) Long studentId,
                         @RequestParam(name = "sectionId", required = false) Long sectionId,
                         RedirectAttributes redirect) {
        Optional<SstsSchedule> existing = scheduleService.findById(id);
        if (existing.isEmpty()) {
            redirect.addFlashAttribute("error", "Schedule not found.");
            return "redirect:" + LIST_URL;
        }

        String error = validate(form, studentId, sectionId);
        if (error == null) {
            error = resolveReferences(form, studentId, sectionId);
        }
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:" + LIST_URL + "/" + id + "/edit";
        }

        SstsSchedule schedule = existing.get();
        copyEditableFields(schedule, form);
        try {
            scheduleService.save(schedule);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That schedule could not be saved. This student may already be "
                    + "enrolled in that section for this term.");
            return "redirect:" + LIST_URL + "/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Schedule updated.");
        return "redirect:" + LIST_URL;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        // The existence check is for the message, not the guarantee: the delete
        // itself is the authority.
        if (scheduleService.findById(id).isEmpty()) {
            redirect.addFlashAttribute("error", "Schedule not found.");
            return "redirect:" + LIST_URL;
        }
        try {
            scheduleService.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That schedule could not be deleted because something still references it. "
                    + "Deactivating the schedule instead keeps the enrolment history.");
            return "redirect:" + LIST_URL;
        }
        redirect.addFlashAttribute("message", "Schedule deleted.");
        return "redirect:" + LIST_URL;
    }

    /**
     * Both dropdowns, populated once per form render. Called from {@code /new}
     * and {@code /{id}/edit} only -- the list page has no reason to pay for
     * them.
     */
    private void addFormOptions(Model model) {
        model.addAttribute("students", studentService.findAll());
        model.addAttribute("sections", sectionService.findAll());
    }

    /**
     * Field validation, returning the message to show or {@code null} when the
     * form is good. Everything the browser can check client-side ({@code
     * required}, {@code maxlength}, {@code pattern}) is re-checked here, because
     * those attributes are a UI affordance rather than a server-side guarantee.
     */
    private String validate(SstsSchedule schedule, Long studentId, Long sectionId) {
        if (studentId == null) {
            return "Student is required.";
        }
        if (sectionId == null) {
            return "Section is required.";
        }
        if (isBlank(schedule.getAcademicYear())) {
            return "Academic year is required.";
        }
        if (schedule.getAcademicYear().length() > ACADEMIC_YEAR_MAX_LENGTH
                || !ACADEMIC_YEAR.matcher(schedule.getAcademicYear()).matches()) {
            return "Academic year must look like 2026-2027.";
        }
        if (isBlank(schedule.getTerm())) {
            return "Term is required.";
        }
        if (schedule.getTerm().length() > TERM_MAX_LENGTH) {
            return "Term must be " + TERM_MAX_LENGTH + " characters or fewer.";
        }
        return null;
    }

    /**
     * Turns the two posted ids into managed references, or returns the message
     * to show. Runs only after {@link #validate} has accepted the ids, so it
     * never sees a null.
     */
    private String resolveReferences(SstsSchedule schedule, Long studentId, Long sectionId) {
        SstsStudent student = studentService.findById(studentId).orElse(null);
        if (student == null) {
            return "That student no longer exists. Reload the page and choose another.";
        }
        SstsSection section = sectionService.findById(sectionId).orElse(null);
        if (section == null) {
            return "That section no longer exists. Reload the page and choose another.";
        }
        schedule.setStudent(student);
        schedule.setSection(section);
        return null;
    }

    /**
     * Copies only the fields the form edits. {@code id} and the timestamps are
     * deliberately absent: {@code target} is the STORED row, so its id and its
     * {@code createdAt} already carry the right values and its {@code updatedAt}
     * is refreshed by the entity's {@code @PreUpdate} hook.
     */
    private void copyEditableFields(SstsSchedule target, SstsSchedule source) {
        target.setStudent(source.getStudent());
        target.setSection(source.getSection());
        target.setAcademicYear(source.getAcademicYear());
        target.setTerm(source.getTerm());
        target.setIsActive(source.isIsActive());
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}