package org.sstamilschool.controller;

import java.math.BigDecimal;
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

import org.sstamilschool.model.SstsCourse;
import org.sstamilschool.service.CourseService;

/**
 * Super-admin CRUD for the ssts_courses table, under the /superadmin/** URL
 * space. Protected by SecurityConfig's
 * .requestMatchers("/superadmin/**").hasRole("SUPER_ADMIN") and @PreAuthorize
 * here as defense in depth -- the same pattern the calendar, team, gallery,
 * announcement, users and roles modules use.
 *
 * <p>Uncached, like users and roles: this is administrative SIS state read once
 * per page view over a handful of rows, so a cached copy could only show a
 * stale course. CourseService therefore has no @Cacheable/@CacheEvict and there
 * is no PATCH eviction endpoint for this module.
 *
 * <p>The form object is the bound SstsCourse entity, so the same mass-assignment
 * surface the other modules have applies: the @InitBinder deny-list below is one
 * of the two layers, and {@link #apply} copying only the allowed fields -- onto
 * the entity loaded from the repository on update -- is the other.
 */
@Controller
@RequestMapping("/superadmin/courses")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class CourseAdminController {

    /** Mirrors SstsCourse's column lengths; maxlength alone is client-side only. */
    static final int CODE_MAX = 20;
    static final int NAME_MAX = 100;
    static final int SUBJECT_MAX = 100;
    static final int LEVEL_MAX = 50;

    static final BigDecimal DEFAULT_CREDITS = new BigDecimal("1.00");
    static final BigDecimal MIN_CREDITS = new BigDecimal("0.01");

    private final CourseService courseService;

    public CourseAdminController(CourseService courseService) {
        this.courseService = courseService;
    }

    /**
     * Mass-assignment deny-list. Without it a client can post any of these and
     * have it bound even though the form never renders them.
     *
     * <p>id/createdAt/updatedAt are server-managed. {@code credits} and
     * {@code isActive} are also denied because neither can be left to the binder:
     * credits is a primitive double, so an empty or unparseable value would fail
     * binding into a 500; and an unticked checkbox is simply ABSENT from the POST,
     * which would leave SstsCourse's {@code isActive = true} field default in
     * place and silently save an inactive course as active. Both arrive as a
     * separate @RequestParam instead, exactly as the roles module reads the
     * immutable role {@code name}.
     */
    @InitBinder("course")
    void denyImmutableFields(WebDataBinder binder) {
        binder.setDisallowedFields("id", "createdAt", "updatedAt", "credits", "isActive");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("courses", courseService.findAll());
        return "superadmin/courses/list";
    }

    @GetMapping("/new")
    public String newCourse(Model model) {
        model.addAttribute("course", new SstsCourse());
        return "superadmin/courses/form";
    }

    @PostMapping
    public String create(@ModelAttribute("course") SstsCourse course,
                         @RequestParam(name = "credits", required = false) String credits,
                         @RequestParam(name = "isActive", required = false) String isActive,
                         RedirectAttributes redirect) {
        String error = validate(course);
        if (error == null) {
            try {
                course.setCredits(parseCredits(credits));
            } catch (IllegalArgumentException e) {
                error = e.getMessage();
            }
        }
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/courses/new";
        }
        course.setIsActive(checked(isActive));
        try {
            courseService.save(course);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That course code is already in use. Please pick another.");
            return "redirect:/superadmin/courses/new";
        }
        redirect.addFlashAttribute("message", "Course created.");
        return "redirect:/superadmin/courses";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        Optional<SstsCourse> course = courseService.findById(id);
        if (course.isEmpty()) {
            return "redirect:/superadmin/courses";
        }
        model.addAttribute("course", course.get());
        return "superadmin/courses/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("course") SstsCourse form,
                         @RequestParam(name = "credits", required = false) String credits,
                         @RequestParam(name = "isActive", required = false) String isActive,
                         RedirectAttributes redirect) {
        Optional<SstsCourse> existing = courseService.findById(id);
        if (existing.isEmpty()) {
            redirect.addFlashAttribute("error", "Course not found.");
            return "redirect:/superadmin/courses";
        }
        String error = validate(form);
        BigDecimal parsed = null;
        if (error == null) {
            try {
                parsed = parseCredits(credits);
            } catch (IllegalArgumentException e) {
                error = e.getMessage();
            }
        }
        if (error != null) {
            redirect.addFlashAttribute("error", error);
            return "redirect:/superadmin/courses/" + id + "/edit";
        }

        SstsCourse course = existing.get();
        apply(course, form, parsed, checked(isActive));
        try {
            courseService.save(course);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That course code is already in use. Please pick another.");
            return "redirect:/superadmin/courses/" + id + "/edit";
        }
        redirect.addFlashAttribute("message", "Course updated.");
        return "redirect:/superadmin/courses";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        Optional<SstsCourse> course = courseService.findById(id);
        if (course.isEmpty()) {
            redirect.addFlashAttribute("error", "Course not found.");
            return "redirect:/superadmin/courses";
        }
        try {
            courseService.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            redirect.addFlashAttribute("error",
                    "That course is still referenced and cannot be deleted.");
            return "redirect:/superadmin/courses";
        }
        redirect.addFlashAttribute("message", "Course deleted.");
        return "redirect:/superadmin/courses";
    }

    /**
     * Copies only the editable columns. Update loads the managed entity from the
     * repository first, so this preserves the id and the createdAt/updatedAt the
     * binder denies -- and it is the second half of the mass-assignment
     * defence, independent of the binder.
     */
    private void apply(SstsCourse target, SstsCourse form, BigDecimal credits, boolean isActive) {
        target.setCode(trimToNull(form.getCode()));
        target.setName(trimToNull(form.getName()));
        target.setSubject(trimToNull(form.getSubject()));
        target.setCredits(credits);
        target.setLevel(trimToNull(form.getLevel()));
        target.setPrerequisites(trimToNull(form.getPrerequisites()));
        target.setIsActive(isActive);
    }

    /** @return an error message, or null when the required fields are usable. */
    private String validate(SstsCourse course) {
        if (isBlank(course.getCode())) {
            return "Course code is required.";
        }
        if (isBlank(course.getName())) {
            return "Course name is required.";
        }
        if (isBlank(course.getSubject())) {
            return "Subject is required.";
        }
        if (course.getCode().length() > CODE_MAX) {
            return "Course code must be " + CODE_MAX + " characters or fewer.";
        }
        if (course.getName().length() > NAME_MAX) {
            return "Course name must be " + NAME_MAX + " characters or fewer.";
        }
        if (course.getSubject().length() > SUBJECT_MAX) {
            return "Subject must be " + SUBJECT_MAX + " characters or fewer.";
        }
        if (course.getLevel() != null && course.getLevel().length() > LEVEL_MAX) {
            return "Level must be " + LEVEL_MAX + " characters or fewer.";
        }
        return null;
    }

    /**
     * credits is a primitive double and the column is numeric(4,2), so the
     * value is parsed here rather than bound: a blank posts the entity default,
     * and the message names the offending value because the form is where a
     * mistake is made.
     */
    private BigDecimal parseCredits(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_CREDITS;
        }
        BigDecimal value;
        try {
            value = new BigDecimal(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Credits must be a number, for example 1.50.");
        }
        if (value.compareTo(MIN_CREDITS) < 0) {
            throw new IllegalArgumentException("Credits must be at least 0.01.");
        }
        if (value.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Credits may have at most two decimal places.");
        }
        return value;
    }

    /**
     * Checkbox semantics: an unticked box is ABSENT from the POST, so absent must
     * mean false. Reading it as a String is what makes that possible -- the
     * boolean field would keep SstsCourse's {@code isActive = true} default and
     * quietly save an inactive course as active. "on" is what an HTML checkbox
     * posts without an explicit value attribute.
     */
    private static boolean checked(String raw) {
        return raw != null
                && ("true".equalsIgnoreCase(raw.trim()) || "on".equalsIgnoreCase(raw.trim()) || "1".equals(raw.trim()));
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}