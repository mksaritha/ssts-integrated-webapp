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

import org.sstamilschool.model.SstsCourse;
import org.sstamilschool.model.SstsSection;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.repository.SstsUserRepository;
import org.sstamilschool.service.CourseService;
import org.sstamilschool.service.SectionService;

/**
 * Super-admin CRUD for course sections, under the /superadmin/** URL space.
 * Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the calendar, team, gallery,
 * announcement and roles modules use.
 *
 * <p>Uncached, matching SectionService: a section roster is administrative SIS
 * state read once per page view, so a cached copy could only show a stale
 * section.
 *
 * <h2>References are posted as ids, not as bound entities</h2>
 * The course and teacher pickers post plain {@code courseId} / {@code teacherId},
 * exactly like the donations module's donor picker. The form never renders
 * {@code course.id} or {@code teacher.id}, so a crafted POST cannot carry a
 * whole {@link SstsCourse} or {@link SstsUser} onto the binder -- which matters
 * because both are {@code @ManyToOne(fetch = LAZY)}, so a hand-built stub would
 * reach {@code save()} as a detached entity holding nothing but an id. Each id
 * is instead re-resolved through {@link CourseService#findById(Long)} /
 * {@link SstsUserRepository#findById(Long)}, so the reference can never dangle.
 *
 * <h2>The row id always comes from the path, never the body</h2>
 * {@link #update(Long, SstsSection, Long, Long, RedirectAttributes)} loads the
 * stored row by its path variable and copies the editable fields onto it, so
 * {@code id} is not bound at all (see {@link #denyImmutableFields}) and a
 * crafted {@code id} param cannot retarget the write onto another row.
 *
 * <p>A section's teacher must be {@code user_type = 'staff'}. That is enforced
 * here and not left to the database: {@code ssts_sections.teacher_id} is a plain
 * FK to {@code ssts_users(id)} and cannot check {@code user_type}, because
 * {@code user_type} is not part of the referenced key -- the same trap
 * {@code ssts_grades.teacher1_id} has.
 */
@Controller
@RequestMapping("/superadmin/sections")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class SectionAdminController {

    /**
     * The academic-year format the school uses everywhere else
     * ({@code ssts_grades.academic_year}, {@code ssts_calendar_events.academic_year}
     * and the {@code AcademicYear} util all agree on it), re-checked here because
     * the form's {@code pattern} is client-side only.
     */
    private static final Pattern ACADEMIC_YEAR = Pattern.compile("^[0-9]{4}-[0-9]{4}$");

    /** Column limits from the entity, re-checked for the same reason. */
    private static final int ROOM_MAX_LENGTH = 50;
    private static final int TERM_MAX_LENGTH = 50;
    private static final int ACADEMIC_YEAR_MAX_LENGTH = 9;

    /** Period numbers and capacities are 1-based positives, per the form. */
    private static final int MIN_PERIOD = 1;
    private static final int MIN_CAPACITY = 1;

    /** Only staff teach a section; parents and volunteers are never offered. */
    private static final String STAFF_USER_TYPE = "staff";

    private final SectionService sectionService;
    private final CourseService courseService;
    private final SstsUserRepository userRepository;

    public SectionAdminController(SectionService sectionService,
                                  CourseService courseService,
                                  SstsUserRepository userRepository) {
        this.sectionService = sectionService;
        this.courseService = courseService;
        this.userRepository = userRepository;
    }

    /**
     * Mass-assignment deny-list. {@code id}, {@code createdAt} and
     * {@code updatedAt} are server-managed: the row id is taken from the path
     * variable on update and the timestamps are owned by the entity's
     * {@code @PrePersist}/{@code @PreUpdate} hooks. Without this a crafted POST
     * could set all three even though the form never renders them.
     */
    @InitBinder("section")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("sections", sectionService.findAll());
        return "superadmin/sections/list";
    }

    @GetMapping("/new")
    public String newSection(Model model) {
        model.addAttribute("section", new SstsSection());
        addFormOptions(model);
        return "superadmin/sections/form";
    }

    @PostMapping
    public String create(@ModelAttribute("section") SstsSection section,
                         @RequestParam(name = "courseId", required = false) Long courseId,
                         @RequestParam(name = "teacherId", required = false) Long teacherId,
                         RedirectAttributes redirect) {
        String error = validate(section, courseId, teacherId);
        if (error == null) {
            error = resolveReferences(section, courseId, teacherId);
        }
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/sections/new";
        }
        try {
            sectionService.save(section);
        } catch (DataIntegrityViolationException e) {
            // The course and teacher were each resolved a moment ago, so this is
            // the delete-then-submit race (or a CHECK the DB owns) surfacing as a
            // 500. Translate it to the same readable message.
            redirect.addFlashAttribute("error",
                    "That section could not be saved. The course or teacher may have "
                            + "been removed; reload the page and try again.");
            return "redirect:/superadmin/sections/new";
        }
        redirect.addFlashAttribute("message", "Section created.");
        return "redirect:/superadmin/sections";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        Optional<SstsSection> section = sectionService.findById(id);
        if (section.isEmpty()) {
            return "redirect:/superadmin/sections";
        }
        model.addAttribute("section", section.get());
        addFormOptions(model);
        return "superadmin/sections/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("section") SstsSection form,
                         @RequestParam(name = "courseId", required = false) Long courseId,
                         @RequestParam(name = "teacherId", required = false) Long teacherId,
                         RedirectAttributes redirect) {
        Optional<SstsSection> existing = sectionService.findById(id);
        if (existing.isEmpty()) {
            redirect.addFlashAttribute("error", "Section not found.");
            return "redirect:/superadmin/sections";
        }

        String error = validate(form, courseId, teacherId);
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/sections/" + id + "/edit";
        }

        SstsSection section = existing.get();
        copyEditableFields(section, form);
        try {
            sectionService.save(section);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That section could not be saved. The course or teacher may have "
                            + "been removed; reload the page and try again.");
            return "redirect:/superadmin/sections/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Section updated.");
        return "redirect:/superadmin/sections";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        Optional<SstsSection> existing = sectionService.findById(id);
        if (existing.isEmpty()) {
            redirect.addFlashAttribute("error", "Section not found.");
            return "redirect:/superadmin/sections";
        }
        try {
            sectionService.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That section is still referenced by enrolment data. Remove it "
                            + "there first.");
        }
        redirect.addFlashAttribute("message", "Section deleted.");
        return "redirect:/superadmin/sections";
    }

    /**
     * Both dropdowns, populated once per form render. Called from {@code /new}
     * and {@code /{id}/edit} only -- the list page has no reason to pay for
     * them.
     */
    private void addFormOptions(Model model) {
        model.addAttribute("courses", courseService.findAll());
        model.addAttribute("staffUsers", userRepository.findByUserType(STAFF_USER_TYPE));
    }

    /**
     * Field validation, returning the message to show or {@code null} when the
     * form is good. Everything the browser can check client-side
     * ({@code required}, {@code maxlength}, {@code min}, {@code pattern}) is
     * re-checked here, because those attributes are a UI affordance rather than
     * a server-side guarantee.
     */
    private String validate(SstsSection section, Long courseId, Long teacherId) {
        if (courseId == null) {
            return "Course is required.";
        }
        if (teacherId == null) {
            return "Teacher is required.";
        }
        if (isBlank(section.getRoom())) {
            return "Room is required.";
        }
        if (section.getRoom().length() > ROOM_MAX_LENGTH) {
            return "Room must be " + ROOM_MAX_LENGTH + " characters or fewer.";
        }
        if (section.getPeriod() == null) {
            return "Period is required.";
        }
        if (section.getPeriod() < MIN_PERIOD) {
            return "Period must be " + MIN_PERIOD + " or greater.";
        }
        if (section.getCapacity() == null) {
            return "Capacity is required.";
        }
        if (section.getCapacity() < MIN_CAPACITY) {
            return "Capacity must be " + MIN_CAPACITY + " or greater.";
        }
        if (isBlank(section.getAcademicYear())) {
            return "Academic year is required.";
        }
        if (section.getAcademicYear().length() > ACADEMIC_YEAR_MAX_LENGTH
                || !ACADEMIC_YEAR.matcher(section.getAcademicYear()).matches()) {
            return "Academic year must look like 2026-2027.";
        }
        if (isBlank(section.getTerm())) {
            return "Term is required.";
        }
        if (section.getTerm().length() > TERM_MAX_LENGTH) {
            return "Term must be " + TERM_MAX_LENGTH + " characters or fewer.";
        }
        return null;
    }

    /**
     * Turns the two posted ids into managed references, or returns the message
     * to show. Runs only after {@link #validate} has accepted the ids, so it
     * never sees a null.
     */
    private String resolveReferences(SstsSection section, Long courseId, Long teacherId) {
        SstsCourse course = courseService.findById(courseId).orElse(null);
        if (course == null) {
            return "That course no longer exists. Reload the page and choose another.";
        }
        SstsUser teacher = userRepository.findById(teacherId).orElse(null);
        if (teacher == null) {
            return "That teacher no longer exists. Reload the page and choose another.";
        }
        if (!STAFF_USER_TYPE.equals(teacher.getUserType())) {
            return "Only a staff account can be assigned as a section teacher.";
        }
        section.setCourse(course);
        section.setTeacher(teacher);
        return null;
    }

    /**
     * Copies only the fields the form edits. {@code id} and the timestamps are
     * deliberately absent: {@code target} is the STORED row, so its id and its
     * {@code createdAt} already carry the right values and its
     * {@code updatedAt} is refreshed by the entity's {@code @PreUpdate} hook.
     */
    private void copyEditableFields(SstsSection target, SstsSection source) {
        target.setCourse(source.getCourse());
        target.setTeacher(source.getTeacher());
        target.setRoom(source.getRoom());
        target.setPeriod(source.getPeriod());
        target.setCapacity(source.getCapacity());
        target.setAcademicYear(source.getAcademicYear());
        target.setTerm(source.getTerm());
        target.setIsActive(source.isIsActive());
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
